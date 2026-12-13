const assert = require('node:assert/strict');
const { EventEmitter } = require('node:events');
const fs = require('node:fs');
const path = require('node:path');
const { test } = require('node:test');
const { promisify } = require('node:util');
const vm = require('node:vm');

const launcher = path.resolve(__dirname, '../../../../frontend/scripts/start-project.cjs');
const source = fs.readFileSync(launcher, 'utf8');
const backend = path.resolve(path.dirname(launcher), '../../backend');
const pgData = path.join(backend, 'test-pgdata');
const defaultHealth = '{"status":"UP"}';

function launchFixture(options = {}) {
  const calls = { listen: [], processes: [], spawn: [], http: [], log: [], errors: [], files: [], killed: [] };
  const events = new EventEmitter();
  let markComplete;
  let markShutdown;
  const complete = new Promise((resolve) => { markComplete = resolve; });
  const shutdown = new Promise((resolve) => { markShutdown = resolve; });
  let nextPid = 100;
  let serverCount = 0;
  let healthCount = 0;
  let currentTime = 1000;
  const fakeProcess = {
    platform: options.platform || 'win32',
    execPath: 'node-test',
    env: { DB_PASSWORD: 'test-only', ...options.env },
    on: events.on.bind(events),
    exit: (code) => {
      markComplete(code);
      markShutdown(code);
    },
    kill: (...args) => {
      calls.killed.push(args);
      if (options.killError) throw new Error('fixture child already exited');
    },
  };
  const net = {
    createServer() {
      const server = new EventEmitter();
      server.listen = (configuration, callback) => {
        calls.listen.push(configuration);
        const error = options.listenErrors?.[serverCount++];
        queueMicrotask(() => error ? server.emit('error', error) : callback());
      };
      server.close = (callback) => callback();
      return server;
    },
  };
  const http = {
    get(url, settings, callback) {
      calls.http.push(url);
      const request = new EventEmitter();
      request.destroy = () => request.emit('error', new Error('fixture timeout'));
      const health = url.endsWith('/auth/health');
      const result = health ? options.health?.[healthCount++] || {} : options.frontend || {};
      queueMicrotask(() => {
        if (result.timeout) return request.emit('timeout');
        if (result.error) return request.emit('error', new Error('fixture unavailable'));
        const response = new EventEmitter();
        response.statusCode = result.status ?? 200;
        response.resume = () => {};
        callback(response);
        if (result.streamError) response.emit('error', new Error('fixture stream'));
        else {
          response.emit('data', result.body ?? defaultHealth);
          response.emit('end');
        }
      });
      return request;
    },
  };
  const execFile = () => {};
  execFile[promisify.custom] = async (command, args, settings) => {
    calls.processes.push({ command, args, settings });
    const result = options.exec?.(command, args);
    if (result instanceof Error) throw result;
    return { stdout: result ?? '{}' };
  };
  const children = {
    execFile,
    spawn(command, args, settings) {
      const child = new EventEmitter();
      child.pid = nextPid++;
      calls.spawn.push({ command, args, settings, child });
      if (command === 'taskkill.exe') queueMicrotask(() => child.emit('exit', 0));
      if (command === 'fixture-pg-ctl') {
        queueMicrotask(() => {
          if (options.pgSpawnError) child.emit('error', new Error('fixture pg_ctl unavailable'));
          else child.emit('exit', args.includes('status') ? options.pgStatus ?? 3 : options.pgStart ?? 0);
        });
      }
      if (command === fakeProcess.execPath) queueMicrotask(() => markComplete('started'));
      return child;
    },
  };
  const fixtures = {
    'node:fs': {
      existsSync: (name) => name.endsWith('PG_VERSION') ? options.pgVersion !== false
        : name.endsWith('postmaster.pid') ? Boolean(options.pidFile)
          : name.endsWith('.env') && options.localEnv != null,
      readFileSync: (name) => name.endsWith('postmaster.pid') ? options.pidFile : options.localEnv,
      mkdirSync: (name) => calls.files.push({ operation: 'mkdir', name }),
      rmSync: (name) => calls.files.push({ operation: 'rm', name }),
    },
    'node:path': path, 'node:net': net, 'node:http': http,
    'node:util': { promisify, parseEnv: options.noParseEnv ? null : require('node:util').parseEnv },
    'node:child_process': children,
  };
  const requireFixture = (name) => {
    assert.ok(Object.hasOwn(fixtures, name), 'Unexpected runtime dependency: ' + name);
    return fixtures[name];
  };
  requireFixture.resolve = (name) => name;
  vm.runInNewContext(source, {
    require: requireFixture, __dirname: path.dirname(launcher), process: fakeProcess,
    console: { log: (...args) => calls.log.push(args.join(' ')), error: (...args) => calls.errors.push(args.join(' ')) },
    URL, Date: { now: () => currentTime }, setTimeout: (callback) => {
      currentTime += options.clockStep || 1000;
      queueMicrotask(callback);
    },
  }, { filename: launcher });
  return { ...calls, events, complete, shutdown };
}

function optionsForLocalDatabase(overrides = {}) {
  return {
    GCMB_LOCAL_PG_CTL: 'fixture-pg-ctl',
    GCMB_LOCAL_PGDATA: 'test-pgdata',
    DB_URL: 'jdbc:postgresql://127.0.0.1:55439/schema39',
    DB_USERNAME: 'fixture-role',
    ...overrides,
  };
}

test('starts backend and frontend only on loopback and keeps backend-only configuration out of frontend', async () => {
  const local = launchFixture({ localEnv: 'SMTP_PASSWORD=fixture-server-only\nSPRING_PROFILES_ACTIVE=dev\n',
    health: [{ body: 'not json' }, { timeout: true }, { streamError: true }, {}] });
  assert.equal(await local.complete, 'started');
  assert.equal(local.listen.length, 4);
  assert.ok(local.listen.every((probe) => probe.host === '127.0.0.1' && probe.exclusive));
  const [java, frontend] = local.spawn;
  assert.match(java.args.at(-1), /mvnw\.cmd.*spring-boot:run/);
  assert.equal(java.settings.env.SMTP_PASSWORD, 'fixture-server-only');
  assert.equal(java.settings.env.SERVER_ADDRESS, '127.0.0.1');
  assert.equal(frontend.settings.env.HOST, '127.0.0.1');
  assert.equal(frontend.settings.env.SMTP_PASSWORD, undefined);
  assert.equal(local.http.length, 4);
  assert.ok(local.files[0].name.endsWith(path.join('target', 'classes', 'db')));
});

test('checks existing PostgreSQL data directory and applies the schema guard before starting processes', async () => {
  const local = launchFixture({
    env: optionsForLocalDatabase({ GCMB_SCHEMA39_REQUIRED: 'true', GCMB_SCHEMA39_STORAGE_SCHEMA: 'gcmb_store' }),
    pgStatus: 0, pidFile: '67\npath\n\n55439\n\n127.0.0.1',
    exec: (command) => path.basename(command) === 'psql.exe'
      ? JSON.stringify({ database: 'schema39', tables: 39, otherTables: 0, data: pgData }) : '',
  });
  assert.equal(await local.complete, 'started');
  const query = local.processes.find(({ command }) => path.basename(command) === 'psql.exe');
  assert.ok(query.args.at(-1).includes("schemaname='gcmb_store'"));
  assert.equal(query.settings.env.PGPASSWORD, 'test-only');
  assert.equal(local.processes.filter(({ command }) => command.endsWith('pg_isready.exe')).length, 1);
});

test('starts a stopped Windows PostgreSQL cluster without placing its password on the command line', async () => {
  const local = launchFixture({
    env: optionsForLocalDatabase(), exec: (command) => command === 'netstat.exe'
      ? 'TCP 127.0.0.1:33890 0.0.0.0:0 LISTENING 12\n' : '',
  });
  assert.equal(await local.complete, 'started');
  const startup = local.processes.find(({ settings }) => settings.env?.GCMB_PG_CTL_ARG);
  assert.equal(startup.settings.env.GCMB_PG_PORT_ARG, '55439');
  assert.equal(startup.settings.env.GCMB_PG_DATA_ARG, pgData);
  assert.doesNotMatch(startup.args.join(' '), /test-only/);
});

test('refuses to start Java when configured PostgreSQL listener belongs to a different data directory', async () => {
  const local = launchFixture({
    env: optionsForLocalDatabase(), pidFile: '67\npath\n\n55439\n\n127.0.0.1',
    exec: (command) => command === 'netstat.exe' ? 'TCP 127.0.0.1:55439 0.0.0.0:0 LISTENING 68\n' : '',
  });
  assert.equal(await local.complete, 1);
  assert.match(local.errors.join('\n'), /PID 68/);
  assert.equal(local.spawn.length, 1);
  assert.equal(local.files.length, 0);
});

test('recognizes an already running project only after checking both health endpoints', async () => {
  const conflict = Object.assign(new Error('in use'), { code: 'EADDRINUSE' });
  const local = launchFixture({ listenErrors: [conflict], exec: () => '{"backend":true,"frontend":true}' });
  await new Promise((resolve) => setImmediate(resolve));
  assert.match(local.log.join('\n'), /Dùng phiên hiện có/);
  assert.deepEqual(local.http, ['http://127.0.0.1:8080/api/v1/auth/health', 'http://127.0.0.1:3000/api/v1/auth/health']);
  assert.equal(local.spawn.length, 0);
});

test('returns a port conflict when a listener is not the running GCMB project', async () => {
  const conflict = Object.assign(new Error('in use'), { code: 'EADDRINUSE' });
  const local = launchFixture({ listenErrors: [conflict], exec: () => '{"backend":true,"frontend":false}' });
  assert.equal(await local.complete, 1);
  assert.match(local.errors.join('\n'), /Không mở được 127\.0\.0\.1:8080/);
  assert.equal(local.spawn.length, 0);
});

test('rejects a mismatched schema before any app process is launched', async () => {
  const local = launchFixture({
    platform: 'linux', env: optionsForLocalDatabase({ GCMB_SCHEMA39_REQUIRED: 'true' }),
    pgStatus: 0, pidFile: '67\npath\n\n55439\n\n127.0.0.1',
    exec: (command) => command === 'psql' ? JSON.stringify({ tables: 112, otherTables: 0, data: pgData }) : '',
  });
  assert.equal(await local.complete, 1);
  assert.match(local.errors.join('\n'), /yêu cầu database39 bảng/);
  assert.equal(local.spawn.length, 1);
});

test('reports missing local settings before attempting any database or service start', async () => {
  const local = launchFixture({ env: { DB_PASSWORD: '' } });
  assert.equal(await local.complete, 1);
  assert.match(local.errors.join('\n'), /Thiếu cấu hình.*DB_PASSWORD/);
  assert.equal(local.spawn.length, 0);
  assert.equal(local.listen.length, 0);
});

test('reuses healthy owned Windows listeners even when the preliminary bind succeeds', async () => {
  const fixture = launchFixture({ exec: (command, args) => args.some((arg) => arg.endsWith('project-processes.ps1'))
    ? '{"8080":42,"3000":43}' : '' });
  await new Promise((resolve) => setImmediate(resolve));
  assert.deepEqual(fixture.http, ['http://127.0.0.1:8080/api/v1/auth/health', 'http://127.0.0.1:3000/dang-nhap']);
  assert.equal(fixture.spawn.length, 0);
  assert.match(fixture.log.join('\n'), /Để khởi động lại backend/);
});

test('stops the two Windows child trees once when the terminal receives a signal', async () => {
  const fixture = launchFixture({ env: { GCMB_USE_SYSTEM_MAVEN: 'true' } });
  assert.equal(await fixture.complete, 'started');
  assert.match(fixture.spawn[0].args.at(-1), /^mvn\.cmd /);
  fixture.events.emit('SIGINT');
  fixture.events.emit('SIGTERM');
  assert.equal(await fixture.shutdown, 0);
  assert.deepEqual(fixture.spawn.filter(({ command }) => command === 'taskkill.exe').map(({ args }) => [...args]),
    [['/pid', '100', '/T', '/F'], ['/pid', '101', '/T', '/F']]);
});

test('stops the other Unix process group and returns the backend exit code', async () => {
  const fixture = launchFixture({ platform: 'linux', killError: true, env: { GCMB_USE_SYSTEM_MAVEN: 'true' } });
  assert.equal(await fixture.complete, 'started');
  const [backendChild, frontendChild] = fixture.spawn;
  assert.equal(backendChild.command, 'mvn');
  assert.equal(frontendChild.settings.detached, true);
  backendChild.child.emit('exit', 7);
  assert.equal(await fixture.shutdown, 7);
  assert.deepEqual(fixture.killed, [[-frontendChild.child.pid, 'SIGTERM']]);
  assert.match(fixture.errors.join('\n'), /Backend đã dừng \(mã 7\)/);
});

test('tears down the failed backend process when readiness never reports UP', async () => {
  const fixture = launchFixture({ platform: 'linux', clockStep: 70000,
    health: [{ status: 503 }, { body: '{"status":"DOWN"}' }, { error: true }] });
  assert.equal(await fixture.complete, 1);
  assert.equal(fixture.spawn[0].command, 'sh');
  assert.equal(fixture.spawn.length, 1);
  assert.deepEqual(fixture.killed, [[-fixture.spawn[0].child.pid, 'SIGTERM']]);
  assert.match(fixture.errors.join('\n'), /Backend chưa sẵn sàng sau 3 phút/);
});

test('rejects a PostgreSQL startup error and does not start the application servers', async () => {
  const fixture = launchFixture({ platform: 'linux', env: optionsForLocalDatabase(), pgStart: 2 });
  assert.equal(await fixture.complete, 1);
  assert.equal(fixture.spawn.filter(({ command }) => command === 'fixture-pg-ctl').length, 2);
  assert.match(fixture.errors.join('\n'), /Không khởi động được PostgreSQL \(mã 2\)/);
});

test('retries temporary PostgreSQL readiness failures before launching Java', async () => {
  let attempts = 0;
  const fixture = launchFixture({ env: optionsForLocalDatabase(), pgStatus: 0,
    pidFile: '67\npath\n\n55439\n\n127.0.0.1',
    exec: (command) => command.endsWith('pg_isready.exe') && ++attempts < 3
      ? Object.assign(new Error('starting'), { code: attempts }) : '' });
  assert.equal(await fixture.complete, 'started');
  assert.equal(attempts, 3);
});
