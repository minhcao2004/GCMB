/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: HuyDV
 * Created: 10/10/2026
 * Description: Khởi động backend và frontend trong một terminal, kiểm tra cấu hình và cổng, đồng thời dừng các tiến trình của phiên.
 */

// One terminal owns both servers. No database/SMTP secrets are passed as arguments.
// Một terminal quản lý cả hai server; không truyền mật khẩu database/SMTP qua đối số tiến trình.
const fs = require('node:fs');
const path = require('node:path');
const net = require('node:net');
const http = require('node:http');
const { parseEnv, promisify } = require('node:util');
const { execFile, spawn } = require('node:child_process');

const frontend = path.resolve(__dirname, '..');
const backend = path.resolve(frontend, '..', 'backend');
const localConfig = path.join(backend, '.env');
const runFile = promisify(execFile);
const children = new Set();
let stopping = false;

// Đọc cấu hình riêng của backend và ưu tiên biến môi trường hệ thống.
function readConfig() {
  if (!parseEnv) throw new Error('Cần Node.js 20.12 trở lên. Hãy cập nhật Node.js rồi chạy lại.');
  let local = {};
  if (fs.existsSync(localConfig)) {
    try { local = parseEnv(fs.readFileSync(localConfig, 'utf8')); }
    catch { throw new Error('Không đọc được backend/.env. Kiểm tra định dạng TEN_BIEN=gia_tri.'); }
  }
  const env = { ...local, ...process.env };
  const required = ['DB_PASSWORD'];
  const missing = required.filter((key) => !env[key]);
  if (missing.length) throw new Error(`Thiếu cấu hình trong backend/.env: ${missing.join(', ')}. Sao chép backend/.env.example thành backend/.env và điền mật khẩu database.`);
  return env;
}

// Trên Windows, pg_ctl có thể không đọc được trạng thái của một tiến trình ở phiên khác.
async function windowsListenerPid(port) {
  const { stdout } = await runFile('netstat.exe', ['-ano', '-p', 'TCP'], { windowsHide: true, timeout: 5000 });
  const listener = stdout.split(/\r?\n/).map((line) => line.trim().split(/\s+/)).find(([protocol, local, peer]) =>
    protocol === 'TCP' && peer === '0.0.0.0:0' && (local === `127.0.0.1:${port}` || local === `0.0.0.0:${port}`));
  return listener ? Number(listener.at(-1)) : null;
}

async function waitForLocalPostgres(pgCtl, port, logFile) {
  const executable = process.platform === 'win32' ? 'pg_isready.exe' : 'pg_isready';
  const pgIsReady = path.join(path.dirname(pgCtl), executable);
  const deadline = Date.now() + 30000;
  while (Date.now() < deadline) {
    try {
      await runFile(pgIsReady, ['-h', '127.0.0.1', '-p', String(port), '-t', '2'], { cwd: backend, windowsHide: true, timeout: 3000 });
      return;
    } catch (error) {
      if (error.code !== 1 && error.code !== 2 && !error.killed) {
        throw new Error('Không kiểm tra được kết nối bằng pg_isready. Kiểm tra bộ công cụ PostgreSQL cạnh pg_ctl.');
      }
    }
    await new Promise((resolve) => setTimeout(resolve, 1000));
  }
  throw new Error(`Cụm PostgreSQL giữ cổng 127.0.0.1:${port} nhưng chưa nhận kết nối sau 30 giây. Xem log tại ${logFile}.`);
}

async function startWindowsPostgres(pgCtl, dataPath, logFile, port) {
  // Start-Process mở console riêng cho cả pg_ctl lẫn các tiến trình PostgreSQL con.
  const script = `
    $ErrorActionPreference = 'Stop'
    $arguments = '-D "{0}" -l "{1}" -o "-h 127.0.0.1 -p {2}" -w -t 30 start' -f $env:GCMB_PG_DATA_ARG, $env:GCMB_PG_LOG_ARG, $env:GCMB_PG_PORT_ARG
    $process = Start-Process -FilePath $env:GCMB_PG_CTL_ARG -WorkingDirectory (Get-Location).Path -ArgumentList $arguments -WindowStyle Hidden -PassThru
    if (!$process.WaitForExit(35000)) { exit 1 }
    exit $process.ExitCode
  `;
  try {
    await runFile('powershell.exe', ['-NoProfile', '-NonInteractive', '-Command', script], {
      cwd: backend,
      windowsHide: true,
      timeout: 40000,
      env: { ...process.env, GCMB_PG_CTL_ARG: pgCtl, GCMB_PG_DATA_ARG: dataPath, GCMB_PG_LOG_ARG: logFile, GCMB_PG_PORT_ARG: String(port) },
    });
    return 0;
  } catch (error) {
    if (error.stderr?.trim()) console.error(error.stderr.trim());
    if (!Number.isInteger(error.code)) throw new Error('Không chạy được PowerShell để khởi động PostgreSQL.');
    return error.code;
  }
}

// Chỉ tự bật cụm PostgreSQL đã được cấu hình cho môi trường local.
async function startLocalPostgres(config) {
  if ((config.SPRING_PROFILES_ACTIVE || 'dev') !== 'dev') return;
  const { GCMB_LOCAL_PGDATA: dataDirectory, GCMB_LOCAL_PG_CTL: pgCtl } = config;
  if (!dataDirectory && !pgCtl) return;
  if (!dataDirectory || !pgCtl) {
    throw new Error('Cần cấu hình cả GCMB_LOCAL_PGDATA và GCMB_LOCAL_PG_CTL trong backend/.env.');
  }

  const jdbcUrl = config.SPRING_DATASOURCE_URL || config.DB_URL || '';
  const endpoint = /^jdbc:postgresql:\/\/127\.0\.0\.1(?::(\d+))?\/[^/?,#]+(?:\?.*)?$/.exec(jdbcUrl);
  const port = Number(endpoint?.[1] ?? 5432);
  if (!endpoint || port < 1 || port > 65535) {
    throw new Error('PostgreSQL tự khởi động cần URL JDBC trỏ tới một database trên 127.0.0.1.');
  }

  const dataPath = path.resolve(backend, dataDirectory);
  if (!fs.existsSync(path.join(dataPath, 'PG_VERSION'))) {
    throw new Error(`Không tìm thấy cụm PostgreSQL tại ${dataPath}. Kiểm tra GCMB_LOCAL_PGDATA.`);
  }

  const windows = process.platform === 'win32';
  const logFile = `${dataPath}.log`;
  const runPgCtl = (args) => new Promise((resolve, reject) => {
    const child = spawn(pgCtl, ['-D', dataPath, ...args], {
      cwd: backend,
      stdio: ['ignore', 'ignore', 'inherit'],
      windowsHide: true,
    });
    child.once('error', () => reject(new Error('Không chạy được pg_ctl. Kiểm tra GCMB_LOCAL_PG_CTL và quyền chạy chương trình.')));
    child.once('exit', resolve);
  });
  const status = await runPgCtl(['status']);
  if (status !== 0 && status !== 3) throw new Error(`Không kiểm tra được cụm PostgreSQL (mã ${status}). Kiểm tra quyền truy cập ${dataPath}.`);

  const listenerPid = windows && status === 3 ? await windowsListenerPid(port) : null;
  if (status === 0 || listenerPid !== null) {
    const pidPath = path.join(dataPath, 'postmaster.pid');
    const pidFile = fs.existsSync(pidPath) ? fs.readFileSync(pidPath, 'utf8').split(/\r?\n/) : [];
    if (listenerPid !== null && Number(pidFile[0]) !== listenerPid) {
      throw new Error(`Cổng 127.0.0.1:${port} đang được tiến trình PID ${listenerPid} sử dụng. Kiểm tra DB_URL và GCMB_LOCAL_PGDATA.`);
    }
    if (Number(pidFile[3]) !== port || pidFile[5] !== '127.0.0.1') {
      throw new Error(`Cụm PostgreSQL đang chạy với địa chỉ khác 127.0.0.1:${port}. Kiểm tra URL JDBC và cấu hình cụm.`);
    }
    await waitForLocalPostgres(pgCtl, port, logFile);
    return;
  }

  console.log(`[GenZ] Đang khởi động PostgreSQL tại 127.0.0.1:${port}…`);
  const started = windows
    ? await startWindowsPostgres(pgCtl, dataPath, logFile, port)
    : await runPgCtl(['-l', logFile, '-o', `-h 127.0.0.1 -p ${port}`, '-w', '-t', '30', 'start']);
  if (started !== 0) {
    throw new Error(`Không khởi động được PostgreSQL (mã ${started}). Xem log tại ${logFile}.`);
  }
}

// Fail before starting Java if this checkout's migrated database was replaced.
async function assertSchema39(config) {
  if (config.GCMB_SCHEMA39_REQUIRED !== 'true') return;
  const storageSchema = config.GCMB_SCHEMA39_STORAGE_SCHEMA || 'gcmb';
  if (!['gcmb', 'gcmb_store'].includes(storageSchema)) throw new Error('Schema lưu trữ39 bảng không hợp lệ.');
  const endpoint = new URL((config.SPRING_DATASOURCE_URL || config.DB_URL || '').replace(/^jdbc:/, ''));
  if (endpoint.hostname !== '127.0.0.1' || !config.GCMB_LOCAL_PGDATA) {
    throw new Error('Schema39 local cần DB_URL trên 127.0.0.1 và GCMB_LOCAL_PGDATA của cụm đã chuyển.');
  }
  const executable = process.platform === 'win32' ? 'psql.exe' : 'psql';
  const psql = path.join(path.dirname(config.GCMB_LOCAL_PG_CTL), executable);
  const sql = `SELECT json_build_object('database',current_database(),'tables',(SELECT count(*) FROM pg_tables WHERE schemaname='${storageSchema}'),'otherTables',(SELECT count(*) FROM pg_tables WHERE schemaname IN ('gcmb','gcmb_store') AND schemaname<>'${storageSchema}'),'data',current_setting('data_directory'))`;
  const { stdout } = await runFile(psql, ['-X', '-w', '-qAt', '-h', endpoint.hostname,
    '-p', endpoint.port || '5432', '-U', config.DB_USERNAME,
    '-d', decodeURIComponent(endpoint.pathname.slice(1)), '-v', 'ON_ERROR_STOP=1', '-c', sql], {
    cwd: backend, windowsHide: true, timeout: 10000,
    env: { ...process.env, PGPASSWORD: config.DB_PASSWORD },
  });
  const actual = JSON.parse(stdout.trim());
  if (actual.tables !== 39 || actual.otherTables !== 0 || path.resolve(actual.data) !== path.resolve(backend, config.GCMB_LOCAL_PGDATA)) {
    throw new Error('Project này yêu cầu database39 bảng đã chuyển, đúng thư mục dữ liệu được cấu hình.');
  }
  console.log(`[GenZ] Đã xác minh ${actual.database}:39 bảng vật lý trong ${storageSchema}.`);
}

// Báo lỗi rõ ràng nếu cổng loopback cần dùng đã bị chiếm.
async function assertFree(port) {
  // Hai server chỉ nghe trên 127.0.0.1; tiến trình IPv6 chỉ nghe ở ::1 không cản phiên này.
  const host = '127.0.0.1';
  await new Promise((resolve, reject) => {
    const server = net.createServer();
    server.once('error', (error) => {
      const detail = `${error.code || 'lỗi socket'}: ${error.message}`;
      const nextStep = error.code === 'EADDRINUSE'
        ? `Kiểm tra tiến trình đang nghe cổng ${port} rồi dừng đúng phiên cũ.`
        : 'Kiểm tra quyền mở socket hoặc cấu hình cổng loại trừ của Windows.';
      reject(new Error(`Không mở được ${host}:${port} (${detail}). ${nextStep} Không tự động chuyển sang cổng khác.`, { cause: error }));
    });
    server.listen({ port, host, exclusive: true }, () => server.close(resolve));
  });
}

// Khởi chạy một server và theo dõi để dừng cả phiên khi server thoát.
function launch(command, args, options, label) {
  const child = spawn(command, args, { ...options, stdio: 'inherit', windowsHide: true, detached: process.platform !== 'win32' });
  children.add(child);
  child.once('error', () => {
    console.error(`[GenZ] Không chạy được ${label}. Kiểm tra Java/Node và quyền chạy chương trình.`);
    void stop(1);
  });
  child.once('exit', (code) => {
    children.delete(child);
    if (!stopping) {
      console.error(`[GenZ] ${label} đã dừng (mã ${code ?? 'signal'}). Xem lỗi phía trên.`);
      void stop(code || 1);
    }
  });
  return child;
}

// Chỉ dừng các tiến trình con do lệnh này tạo ra.
async function stop(code = 0) {
  if (stopping) return;
  stopping = true;
  const ownedChildren = [...children];
  if (ownedChildren.length) console.log('\n[GenZ] Đang dừng backend và frontend của phiên này…');
  await Promise.all(ownedChildren.map((child) => new Promise((resolve) => {
    if (!child.pid) return resolve();
    if (process.platform === 'win32') {
      // Chỉ dừng cây tiến trình do lệnh này tạo, không dừng theo tên hay cổng.
      const killer = spawn('taskkill.exe', ['/pid', String(child.pid), '/T', '/F'], { stdio: 'ignore', windowsHide: true });
      killer.once('exit', resolve); killer.once('error', resolve);
    } else {
      try { process.kill(-child.pid, 'SIGTERM'); } catch { /* already exited */ }
      resolve();
    }
  })));
  process.exit(code);
}

// Chỉ coi backend sẵn sàng khi health API trả đúng trạng thái UP.
function backendReady(port = 8080) {
  return new Promise((resolve) => {
    const request = http.get(`http://127.0.0.1:${port}/api/v1/auth/health`, {
      timeout: 1500,
      headers: { Accept: 'application/json' },
    }, (response) => {
      let body = '';
      response.on('data', (chunk) => { if (body.length < 8192) body += chunk; });
      response.on('error', () => resolve(false));
      response.on('end', () => {
        try { const data = JSON.parse(body); resolve(response.statusCode === 200 && data.status === 'UP'); }
        catch { resolve(false); }
      });
    });
    request.on('timeout', () => request.destroy());
    request.on('error', () => resolve(false));
  });
}


async function projectAlreadyRunning() {
  if (process.platform !== 'win32') return false;

  try {
    const { stdout } = await runFile('powershell.exe', [
      '-NoProfile', '-NonInteractive', '-ExecutionPolicy', 'Bypass',
      '-File', path.join(__dirname, 'check-project-listeners.ps1'),
      '-BackendDirectory', backend, '-FrontendDirectory', frontend,
    ], { windowsHide: true, timeout: 10000 });
    const listeners = JSON.parse(stdout);
    if (listeners.backend !== true || listeners.frontend !== true) return false;
  } catch {
    return false;
  }

  const [backendUp, proxyUp] = await Promise.all([backendReady(), backendReady(3000)]);
  return backendUp && proxyUp;
}

async function reuseRunningProject(config) {
  if (process.platform !== 'win32') return false;
  let owners;
  try {
    const { stdout } = await runFile('powershell.exe', ['-NoProfile', '-NonInteractive', '-ExecutionPolicy', 'Bypass',
      '-File', path.join(__dirname, 'project-processes.ps1')], {
      cwd: frontend, windowsHide: true, timeout: 15000,
      env: { ...process.env, GCMB_CHECK_BACKEND: backend, GCMB_CHECK_FRONTEND: frontend },
    });
    owners = JSON.parse(stdout.trim());
  } catch { return false; }
  if (!owners['8080'] || !owners['3000'] || !(await backendReady())) return false;
  const frontendReady = await new Promise((resolve) => {
    const request = http.get('http://127.0.0.1:3000/dang-nhap', { headers: { Accept: 'text/html' }, timeout: 3000 }, (response) => {
      response.resume(); resolve(response.statusCode === 200);
    });
    request.on('timeout', () => request.destroy()); request.on('error', () => resolve(false));
  });
  if (!frontendReady) return false;
  await startLocalPostgres(config);
  await assertSchema39(config);
  console.log('[GenZ] GCMB đang chạy sẵn tại http://localhost:3000/dang-nhap. Dùng phiên hiện có.');
  console.log('[GenZ] Để khởi động lại backend, nhấn Ctrl+C ở terminal của phiên cũ rồi chạy npm start.');
  return true;

}

// Khởi động backend trước, đợi sẵn sàng rồi mới mở frontend.
async function main() {
  const config = readConfig();

  try {
    await assertFree(8080);
    await assertFree(3000);
  } catch (error) {
    if (error.cause?.code !== 'EADDRINUSE' || !(await projectAlreadyRunning())) throw error;
    console.log('[GenZ] GCMB đang chạy tại http://localhost:3000/dang-nhap. Dùng phiên hiện có.');
    return;
  }

  if (await reuseRunningProject(config)) return;
  await assertFree(8080);
  await assertFree(3000);

  await startLocalPostgres(config);
  await assertSchema39(config);
  const temporary = path.join(backend, 'target', 'dev-tmp');
  const migrationOutput = path.join(backend, 'target', 'classes', 'db');
  // Rebuild all generated Flyway locations after switching a database's migration track.
  if (!path.resolve(migrationOutput).startsWith(path.resolve(backend, 'target') + path.sep)) {
    throw new Error('Đường dẫn build migration nằm ngoài backend/target.');
  }
  fs.rmSync(migrationOutput, { recursive: true, force: true });
  fs.mkdirSync(temporary, { recursive: true });
  const backendEnv = {
    ...config,
    SPRING_PROFILES_ACTIVE: config.SPRING_PROFILES_ACTIVE || 'dev',
    AUTH_SECURE_COOKIE: config.AUTH_SECURE_COOKIE || 'false',
    FRONTEND_ORIGIN: 'http://localhost:3000',
    SERVER_PORT: '8080', SERVER_ADDRESS: '127.0.0.1',
    TEMP: temporary, TMP: temporary,
    // Đường dẫn tạm ngắn cũng tránh giới hạn độ dài socket của Java 17 trên Windows.
    JAVA_TOOL_OPTIONS: `${config.JAVA_TOOL_OPTIONS || ''} -Djava.io.tmpdir="${temporary}" -Dspring.devtools.restart.enabled=false`.trim(),
  };
  console.log('[GenZ] Đang khởi động backend và kết nối PostgreSQL…');
  const useSystemMaven = config.GCMB_USE_SYSTEM_MAVEN === 'true';
  if (process.platform === 'win32') {
    const maven = useSystemMaven ? 'mvn.cmd' : 'mvnw.cmd';
    launch(process.env.ComSpec || 'cmd.exe', ['/d', '/s', '/c', `${maven} -Dmaven.test.skip=true spring-boot:run`], { cwd: backend, env: backendEnv }, 'Backend');
  } else if (useSystemMaven) {
    launch('mvn', ['-Dmaven.test.skip=true', 'spring-boot:run'], { cwd: backend, env: backendEnv }, 'Backend');
  } else {
    launch('sh', ['./mvnw', '-Dmaven.test.skip=true', 'spring-boot:run'], { cwd: backend, env: backendEnv }, 'Backend');
  }
  const deadline = Date.now() + 180000;
  while (!stopping && Date.now() < deadline) {
    if (await backendReady()) {
      console.log('[GenZ] Backend sẵn sàng. Đang mở http://localhost:3000/dang-nhap');
      // Không chuyển .env của backend (database/SMTP) sang tiến trình frontend.
      launch(process.execPath, [require.resolve('react-scripts/scripts/start.js')], {
        cwd: frontend,
        // CRA có thể tạo allowedHosts rỗng khi Windows không tìm được IP LAN riêng.
        // Server phát triển chỉ nghe loopback nên không cần kiểm tra host tại đây.
        env: {
          ...process.env,
          PORT: '3000',
          HOST: '127.0.0.1',
          DANGEROUSLY_DISABLE_HOST_CHECK: 'true',
          REACT_APP_API_BASE_URL: '/api/v1',
        },
      }, 'Frontend');
      return;
    }
    await new Promise((resolve) => setTimeout(resolve, 1000));
  }
  if (!stopping) throw new Error('Backend chưa sẵn sàng sau 3 phút. Kiểm tra PostgreSQL, cấu hình và lỗi khởi động phía trên.');
}

process.on('SIGINT', () => void stop(0));
process.on('SIGTERM', () => void stop(0));
main().catch((error) => { console.error(`[GenZ] ${error.message}`); void stop(1); });
