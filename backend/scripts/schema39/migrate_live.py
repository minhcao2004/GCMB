"""Migrate a private snapshot of this project's real V83 database to schema39.

The 112-table source is read-only. No source database is dropped or compacted.
Private dumps/config snapshots/reports stay under ignored .local/schema39-live/.
"""

import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone, timedelta
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
from urllib.parse import urlsplit

sys.dont_write_bytecode = True
import compact

ROOT = Path(__file__).resolve().parents[3]
LOCAL = ROOT / '.local/schema39-live'
DATA = LOCAL / 'pgdata'
PG = Path(r'C:/Program Files/PostgreSQL/18/bin')
SOURCE_DATA = ROOT / 'backend/target/gcmb-2026-realdata-pgdata'
SOURCE_PORT, TARGET_PORT = 55433, 55459
DATABASE = 'gcmb'
CHECK_DATABASE = 'gcmb_schema39_validation'
SETTINGS = '-c timezone=Asia/Ho_Chi_Minh -c datestyle=ISO,YMD -c extra_float_digits=3'


def config(path=None):
    path = Path(path or ROOT / 'backend/.env')
    code = "const f=require('fs'),u=require('util');process.stdout.write(JSON.stringify(u.parseEnv(f.readFileSync(process.argv[1],'utf8'))))"
    return json.loads(subprocess.check_output(['node', '-e', code, str(path)], text=True))


class Database:
    def __init__(self, port, user, password, database=DATABASE, readonly=False):
        self.port, self.user, self.database = port, user, database
        self.env = {**os.environ, 'PGPASSWORD': password, 'PGCONNECT_TIMEOUT': '10',
                    'PGCLIENTENCODING': 'UTF8', 'PGOPTIONS': SETTINGS +
                    (' -c default_transaction_read_only=on' if readonly else '')}

    def connection(self):
        return ['-h', '127.0.0.1', '-p', str(self.port), '-U', self.user, '-w', '-d', self.database]

    def command(self):
        return [str(PG / 'psql.exe'), '-X', '-qAt', '-v', 'ON_ERROR_STOP=1', *self.connection()]

    def sql(self, sql):
        return subprocess.check_output(self.command(), input=sql, encoding='utf-8', env=self.env).strip()

    def json(self, sql):
        return json.loads(self.sql(sql))

    def guard(self, expected_data, expected_tables=None):
        actual = self.json("SELECT json_build_object('database',current_database(),'port',inet_server_port(),"
                           "'directory',current_setting('data_directory'),'tables',"
                           "(SELECT count(*) FROM pg_tables WHERE schemaname='gcmb'));")
        if (actual['database'] != self.database or actual['port'] != self.port
                or Path(actual['directory']).resolve() != Path(expected_data).resolve()
                or (expected_tables is not None and actual['tables'] != expected_tables)):
            raise ValueError(f'Unexpected database identity: {actual}')
        return actual


def digest(file):
    result = hashlib.sha256()
    with Path(file).open('rb') as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b''):
            result.update(chunk)
    return result.hexdigest()


def fingerprint(db, names):
    """Compare unambiguous COPY bytes including NULLs, duplicates and all columns."""
    def one(item):
        schema, name = item
        table = compact.identifier(schema) + '.' + compact.identifier(name)
        # JSON sorting is deterministic for duplicate/no-PK report rows too. COPY
        # binary carries the original values; JSON is used solely as a sort key.
        query = f'COPY (SELECT * FROM {table} t ORDER BY row_to_json(t)::text COLLATE "C") TO STDOUT (FORMAT binary);'
        result = hashlib.sha256()
        with subprocess.Popen(db.command() + ['-c', query], stdout=subprocess.PIPE,
                              stderr=subprocess.PIPE, env=db.env) as process:
            for chunk in iter(lambda: process.stdout.read(1024 * 1024), b''):
                result.update(chunk)
            error = process.stderr.read().decode('utf-8', errors='replace')
            if process.wait():
                raise RuntimeError(f'Fingerprint failed for {table}: {error[:400]}')
        count = int(db.sql(f'SELECT count(*) FROM {table};'))
        return schema + '.' + name, {'rows': count, 'sha256': result.hexdigest()}
    with ThreadPoolExecutor(max_workers=4) as workers:
        return dict(workers.map(one, names))


def assert_equal(left, right, label):
    differences = [name for name in left if left[name] != right.get(name)]
    if differences or set(right) != set(left):
        raise ValueError(f'{label}: data mismatch in {differences}')


def write_json(path, value):
    Path(path).write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


def preflight(source):
    source.guard(SOURCE_DATA, 112)
    if int(source.sql("SELECT count(*) FROM pg_stat_activity WHERE datname=current_database() "
                      "AND pid<>pg_backend_pid() AND backend_type='client backend';")):
        raise ValueError('Stop applications using the source before taking the cutover snapshot.')
    catalog = source.json(compact.CATALOG)
    compact.check_catalog(catalog, port=SOURCE_PORT, database=DATABASE, data_dir=SOURCE_DATA)
    unsupported = source.json("""SELECT json_build_object(
      'rls',(SELECT count(*) FROM pg_class WHERE relnamespace='gcmb'::regnamespace AND (relrowsecurity OR relforcerowsecurity)),
      'customTypes',(SELECT count(*) FROM pg_type WHERE typnamespace='gcmb'::regnamespace AND typtype IN ('e','d')),
      'rules',(SELECT count(*) FROM pg_rules WHERE schemaname='gcmb'),
      'grants',(SELECT count(*) FROM pg_class WHERE relnamespace='gcmb'::regnamespace AND relacl IS NOT NULL),
      'sequences',(SELECT count(*) FROM pg_sequences WHERE schemaname='gcmb'),
      'foreignSetDefault',(SELECT count(*) FROM pg_constraint WHERE connamespace='gcmb'::regnamespace AND (confdeltype='d' OR confupdtype='d')),
      'customCollations',(SELECT count(*) FROM pg_attribute a JOIN pg_type t ON t.oid=a.atttypid
         WHERE a.attrelid IN(SELECT oid FROM pg_class WHERE relnamespace='gcmb'::regnamespace)
         AND a.attnum>0 AND a.attcollation<>t.typcollation AND a.attcollation<>0));""")
    if any(unsupported.values()):
        raise ValueError(f'Custom source features require a migration review: {unsupported}')
    return catalog


def start_cluster(cfg, locale):
    if DATA.exists():
        raise ValueError('Target PGDATA already exists; never overwrite an existing cluster.')
    LOCAL.mkdir(parents=True, exist_ok=True)
    password_file = LOCAL / 'init-password.private'
    password_file.write_text(cfg['DB_PASSWORD'] + '\n', encoding='utf-8')
    try:
        subprocess.run([str(PG / 'initdb.exe'), '-D', str(DATA), '-U', cfg['DB_USERNAME'],
                        '-A', 'scram-sha-256', '--pwfile', str(password_file), '-E', 'UTF8',
                        '--locale-provider=libc', '--lc-collate=' + locale['collate'],
                        '--lc-ctype=' + locale['ctype']], check=True, stdout=subprocess.DEVNULL)
    finally:
        password_file.unlink(missing_ok=True)
    # Start-Process without -Wait: on Windows -Wait waits for the entire server tree.
    script = """$ErrorActionPreference='Stop'
    $p=Start-Process -FilePath $env:GCMB_PG_EXE -ArgumentList '-D',('"'+$env:GCMB_PG_DATA+'"'),'-h','127.0.0.1','-p','55459' -WindowStyle Hidden -PassThru -RedirectStandardOutput $env:GCMB_PG_OUT -RedirectStandardError $env:GCMB_PG_ERR
    """
    subprocess.run(['powershell.exe', '-NoProfile', '-NonInteractive', '-Command', script], check=True,
                   env={**os.environ, 'GCMB_PG_EXE': str(PG / 'postgres.exe'), 'GCMB_PG_DATA': str(DATA),
                        'GCMB_PG_OUT': str(LOCAL / 'postgres.out.log'), 'GCMB_PG_ERR': str(LOCAL / 'postgres.err.log')})
    import time
    target = Database(TARGET_PORT, cfg['DB_USERNAME'], cfg['DB_PASSWORD'], 'postgres')
    for _ in range(40):
        ready = subprocess.run([str(PG / 'pg_isready.exe'), '-h', '127.0.0.1', '-p', str(TARGET_PORT),
                                '-U', cfg['DB_USERNAME'], '-d', 'postgres', '-t', '1'],
                               env=target.env, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        if ready.returncode == 0:
            target.guard(DATA)
            return
        time.sleep(.25)
    raise RuntimeError('New schema39 cluster did not become ready.')


def restore(db, archive):
    admin = Database(db.port, db.user, db.env['PGPASSWORD'], 'postgres')
    admin.guard(DATA)
    subprocess.run([str(PG / 'createdb.exe'), '-h', '127.0.0.1', '-p', str(db.port), '-U', db.user,
                    '-w', '-T', 'template0', db.database], env=db.env, check=True)
    subprocess.run([str(PG / 'pg_restore.exe'), *db.connection(), '--no-owner', '--no-privileges',
                    '--exit-on-error', '--single-transaction', str(archive)], env=db.env, check=True)


def prepare(resume=None):
    cfg = config()
    if urlsplit(cfg['DB_URL'].removeprefix('jdbc:')).port != SOURCE_PORT:
        raise ValueError('Preparation requires the original source URL on port55433.')
    source = Database(SOURCE_PORT, cfg['DB_USERNAME'], cfg['DB_PASSWORD'], readonly=True)
    catalog = preflight(source)
    locale = source.json("SELECT json_build_object('collate',datcollate,'ctype',datctype) FROM pg_database WHERE datname=current_database();")
    size = int(source.sql('SELECT pg_database_size(current_database());'))
    if shutil.disk_usage(ROOT).free < max(2_000_000_000, size * 5):
        raise ValueError('Not enough free disk space for protected backup, restore and verification copy.')
    names = [('gcmb', name) for name in sorted(catalog['tables'])] + [('gcmb', name) for name in sorted(catalog['views'])] + [('public', 'flyway_schema_history')]
    print('Fingerprinting112 business relations,8 report views and Flyway history.', flush=True)
    if resume:
        backup = Path(resume).resolve()
        if backup.parent != LOCAL.resolve() or not backup.name.startswith('migration-'):
            raise ValueError('Resume must name a protected migration directory in this checkout.')
        if (backup / 'backend.env.before').read_bytes() != (ROOT / 'backend/.env').read_bytes():
            raise ValueError('Source configuration no longer matches the protected snapshot.')
        before = json.loads((backup / 'source-fingerprints.json').read_text(encoding='utf-8'))
        assert_equal(before, fingerprint(source, names), 'Source unchanged before resume')
        archive = backup / 'source112.dump'
    else:
        if DATA.exists():
            raise ValueError('Existing target cluster: use an explicitly reviewed snapshot resume.')
        stamp = datetime.now(timezone(timedelta(hours=7))).strftime('%Y%m%d-%H%M%S')
        backup = LOCAL / ('migration-' + stamp)
        backup.mkdir(parents=True, exist_ok=False)
        shutil.copy2(ROOT / 'backend/.env', backup / 'backend.env.before')
        write_json(backup / 'source-catalog.json', catalog)
        before = fingerprint(source, names)
        write_json(backup / 'source-fingerprints.json', before)
        archive = backup / 'source112.dump'
        subprocess.run([str(PG / 'pg_dump.exe'), *source.connection(), '-Fc', '--no-owner', '--no-privileges',
                        '-f', str(archive)], check=True, env=source.env)
    archive_hash = digest(archive)
    print(f'Protected source snapshot created ({archive.stat().st_size} bytes).', flush=True)
    if resume and DATA.exists():
        admin = Database(TARGET_PORT, cfg['DB_USERNAME'], cfg['DB_PASSWORD'], 'postgres')
        admin.guard(DATA)
        if int(admin.sql("SELECT count(*) FROM pg_database WHERE datname IN ('gcmb','gcmb_schema39_validation');")):
            raise ValueError('Resume requires an empty target cluster; existing databases are never overwritten.')
    else:
        start_cluster(cfg, locale)
    target = Database(TARGET_PORT, cfg['DB_USERNAME'], cfg['DB_PASSWORD'])
    restore(target, archive)
    target.guard(DATA, 112)
    assert_equal(before, fingerprint(target, names), 'Restored112 snapshot')
    target_catalog = target.json(compact.CATALOG)
    compact.check_catalog(target_catalog, port=TARGET_PORT, database=DATABASE, data_dir=DATA)
    # Check both Python and transaction guards against the exact new destination.
    guard = f"""DO $$ BEGIN
      IF current_database()<>{compact.literal(DATABASE)} OR inet_server_port()<>{TARGET_PORT}
         OR replace(current_setting('data_directory'), chr(92), '/')<>{compact.literal(DATA.as_posix())} THEN
        RAISE EXCEPTION 'Expected the new schema39 live destination';
      END IF;
    END $$;"""
    sql = compact.build_sql(target_catalog, guard_sql=guard)
    (backup / 'schema39.sql').write_text(sql, encoding='utf-8')
    write_json(LOCAL / 'table-map.json', {name: {'storage': storage, 'columns': columns}
                for name, (storage, columns) in compact.physical_mapping(target_catalog['tables']).items()})
    print('Compacting only the restored target, with row comparison inside the transaction.', flush=True)
    subprocess.run(target.command() + ['-f', str(backup / 'schema39.sql')], env=target.env,
                   check=True, stdout=subprocess.DEVNULL)
    target.guard(DATA, 39)
    after = fingerprint(target, names)
    assert_equal(before, after, 'Schema39 final data')
    assert_equal(before, fingerprint(source, names), 'Source unchanged during migration')
    stats = target.json("""SELECT json_build_object(
      'tables',(SELECT count(*) FROM pg_tables WHERE schemaname='gcmb'),
      'views',(SELECT count(*) FROM pg_views WHERE schemaname='gcmb'),
      'foreignKeys',(SELECT count(*) FROM pg_constraint WHERE connamespace='gcmb'::regnamespace AND contype='f'),
      'exclusions',(SELECT count(*) FROM pg_constraint WHERE connamespace='gcmb'::regnamespace AND contype='x'),
      'unvalidatedConstraints',(SELECT count(*) FROM pg_constraint WHERE connamespace='gcmb'::regnamespace AND NOT convalidated),
      'invalidIndexes',(SELECT count(*) FROM pg_index WHERE indrelid IN(SELECT oid FROM pg_class WHERE relnamespace='gcmb'::regnamespace) AND NOT indisvalid));""")
    assert stats['tables'] == 39 and stats['views'] == 86 and stats['foreignKeys'] == 314 and stats['exclusions'] == 5, stats
    assert stats['unvalidatedConstraints'] == 0 and stats['invalidIndexes'] == 0, stats
    write_json(backup / 'target-fingerprints.json', after)
    archive39 = backup / 'schema39-full.dump'
    subprocess.run([str(PG / 'pg_dump.exe'), *target.connection(), '-Fc', '--no-owner', '--no-privileges',
                    '-f', str(archive39)], check=True, env=target.env)
    validation = Database(TARGET_PORT, cfg['DB_USERNAME'], cfg['DB_PASSWORD'], CHECK_DATABASE)
    restore(validation, archive39)
    validation.guard(DATA, 39)
    assert_equal(after, fingerprint(validation, names), 'Disposable validation copy')
    report = {
        'createdAt': datetime.now(timezone(timedelta(hours=7))).isoformat(),
        'source': {'port': SOURCE_PORT, 'database': DATABASE, 'directory': str(SOURCE_DATA)},
        'target': {'port': TARGET_PORT, 'database': DATABASE, 'directory': str(DATA)},
        'backupDirectory': str(backup), 'sourceArchive': str(archive), 'sourceArchiveSha256': archive_hash,
        'schema39Archive': str(archive39), 'schema39ArchiveSha256': digest(archive39),
        'configurationSnapshot': str(backup / 'backend.env.before'), 'statistics': stats,
        'businessRows': sum(before['gcmb.' + name]['rows'] for name in catalog['tables']),
        'businessRelationsCompared': 112, 'reportViewsCompared': 8, 'flywayHistoryCompared': True,
        'fingerprintsMatched': True, 'sourceUnchanged': True, 'passwordHashesUnchanged': True,
        'validationDatabase': CHECK_DATABASE, 'sourceFingerprints': str(backup / 'source-fingerprints.json'),
        'targetFingerprints': str(backup / 'target-fingerprints.json'), 'activated': False,
        'flywayLocations': cfg['SPRING_FLYWAY_LOCATIONS'],
    }
    write_json(LOCAL / 'migration-report.json', report)
    print(json.dumps(report, ensure_ascii=False, indent=2), flush=True)


def activate():
    report = json.loads((LOCAL / 'migration-report.json').read_text(encoding='utf-8'))
    if report['activated']:
        raise ValueError('Already activated; do not repeat cutover over user changes.')
    api = json.loads((LOCAL / 'api-verification.json').read_text(encoding='utf-8'))
    if (api.get('success') is not True or api.get('passed') != api.get('total')
            or api.get('total', 0) < 50 or api.get('validationDatabase') != CHECK_DATABASE
            or api.get('databasePort') != TARGET_PORT or api.get('backendPort') != 18059
            or api.get('passwordHashesUnchanged') is not True):
        raise ValueError('The disposable real-data API verification must pass before cutover.')
    cfg = config(report['configurationSnapshot'])
    source = Database(SOURCE_PORT, cfg['DB_USERNAME'], cfg['DB_PASSWORD'], readonly=True)
    preflight(source)
    target = Database(TARGET_PORT, cfg['DB_USERNAME'], cfg['DB_PASSWORD'])
    target.guard(DATA, 39)
    expected = json.loads(Path(report['sourceFingerprints']).read_text(encoding='utf-8'))
    names = [tuple(name.split('.', 1)) for name in expected]
    assert_equal(expected, fingerprint(source, names), 'Source before cutover')
    assert_equal(expected, fingerprint(target, names), 'Target before cutover')
    env_file = ROOT / 'backend/.env'
    if env_file.read_bytes() != Path(report['configurationSnapshot']).read_bytes():
        raise ValueError('Backend configuration changed after snapshot; review before cutover.')
    text = env_file.read_text(encoding='utf-8-sig')
    updates = {'DB_URL': 'jdbc:postgresql://127.0.0.1:55459/gcmb',
               'GCMB_LOCAL_PGDATA': '../.local/schema39-live/pgdata',
               'GCMB_LOCAL_PG_CTL': '"C:/Program Files/PostgreSQL/18/bin/pg_ctl.exe"',
               'GCMB_SCHEMA39_REQUIRED': 'true'}
    for key, value in updates.items():
        pattern = re.compile(r'^' + re.escape(key) + r'=.*$', re.MULTILINE)
        text = pattern.sub(lambda match: key + '=' + value, text) if pattern.search(text) else text.rstrip() + '\n' + key + '=' + value + '\n'
    temporary = env_file.with_name('.env.schema39-pending')
    temporary.write_text(text, encoding='utf-8')
    os.replace(temporary, env_file)
    report['activated'] = True
    report['apiVerification'] = {'report': str(LOCAL / 'api-verification.json'),
                                 'passed': api['passed'], 'total': api['total'], 'month': api['month']}
    report['activatedAt'] = datetime.now(timezone(timedelta(hours=7))).isoformat()
    write_json(LOCAL / 'migration-report.json', report)
    print('Original GCMB project now points to the verified39-table real-data database.')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=['prepare', 'activate'])
    parser.add_argument('--resume', type=Path, help='Resume an existing snapshot into an empty target cluster only')
    args = parser.parse_args()
    if args.action == 'prepare':
        prepare(args.resume)
    else:
        activate()


if __name__ == '__main__':
    main()
