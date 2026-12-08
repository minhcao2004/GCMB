# Dedicated demo copy for serving-employee availability tests; never uses backend/.env.
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../..'))
$backend = Join-Path $root 'backend'
$pg = 'C:/Program Files/PostgreSQL/18/bin'
& (Join-Path $PSScriptRoot 'start-cluster.ps1')
if ($LASTEXITCODE -ne 0) { throw 'Cannot start isolated lab cluster.' }
$connection = @('-X','-w','-qAt','-h','127.0.0.1','-p','55439','-U','gcmb_lab','-v','ON_ERROR_STOP=1')
$directory = & "$pg/psql.exe" @connection -d postgres -c 'SHOW data_directory'
$expected = [IO.Path]::GetFullPath((Join-Path $backend 'target/schema39-lab/pgdata'))
if ($LASTEXITCODE -ne 0 -or [IO.Path]::GetFullPath($directory) -ne $expected) { throw 'Unexpected test cluster.' }
$database = 'gcmb_staff_availability_test'
$exists = & "$pg/psql.exe" @connection -d postgres -c "SELECT count(*) FROM pg_database WHERE datname='$database'"
if ($LASTEXITCODE -ne 0) { throw 'Cannot inspect lab database.' }
if ($exists -eq '0') {
    & "$pg/createdb.exe" -h 127.0.0.1 -p 55439 -U gcmb_lab -w -T template0 $database
    if ($LASTEXITCODE -ne 0) { throw 'Cannot create test database.' }
    & "$pg/psql.exe" @connection -d $database -f (Join-Path $PSScriptRoot 'sql/gcmb_schema39_v83.sql') | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Cannot import demo39 seed.' }
}
$tables = & "$pg/psql.exe" @connection -d $database -c "SELECT count(*) FROM pg_tables WHERE schemaname='gcmb'"
if ($LASTEXITCODE -ne 0 -or $tables -ne '39') { throw 'Expected39 tables in test copy; refusing to overwrite.' }
$stage = Join-Path $backend 'target/staff-status/migrations'
New-Item -ItemType Directory -Path $stage -Force | Out-Null
# The alternative gcmb_store V84 is incompatible with this older wide-table prototype.
# Stage the prototype's meInvoice V84/V85 without modifying either source migration.
Get-ChildItem -LiteralPath (Join-Path $backend 'src/main/resources/db/migration') -File -Filter '*.sql' |
    Where-Object Name -ne 'V84__consolidate_into_39_store_tables.sql' |
    ForEach-Object { Copy-Item -LiteralPath $_.FullName -Destination (Join-Path $stage $_.Name) }
Get-ChildItem -LiteralPath (Join-Path $backend 'src/main/resources/db/migration-wide39') -File -Filter '*.sql' |
    ForEach-Object { Copy-Item -LiteralPath $_.FullName -Destination (Join-Path $stage $_.Name) }
$env:SPRING_APPLICATION_JSON = @{
    server = @{ address = '127.0.0.1'; port = 18059 }
    spring = @{
        datasource = @{ url = "jdbc:postgresql://127.0.0.1:55439/$database"; username = 'gcmb_lab'; password = 'lab-only' }
        profiles = @{ active = 'dev' }
        flyway = @{ enabled = $true; 'validate-on-migrate' = $true; locations = @('filesystem:target/staff-status/migrations','filesystem:src/main/resources/db/migration-equipment-first','filesystem:src/main/resources/db/migration-checkout-first') }
        devtools = @{ restart = @{ enabled = $false }; livereload = @{ enabled = $false } }
        config = @{ import = '' }
        mail = @{ host = '127.0.0.1'; port = 1; username = ''; password = '' }
    }
    gcmb = @{ auth = @{ 'secure-cookie' = $false; 'frontend-origin' = 'http://127.0.0.1:30059' }; cloudinary = @{ enabled = $false }; attachments = @{ 'storage-dir' = 'target/staff-status/attachments'; s3 = @{ bucket = '' } } }
} | ConvertTo-Json -Depth 8 -Compress
$env:CHECKOUT_VAT_ENABLED = 'true'
$env:MEINVOICE_ENABLED = 'false'
$env:GCMB_AI_ENABLED = 'false'
$env:SPRING_DEVTOOLS_RESTART_ENABLED = 'false'
$env:JAVA_TOOL_OPTIONS = '-Dspring.devtools.restart.enabled=false'
Push-Location $backend
try { & ./mvnw.cmd -DskipTests spring-boot:run }
finally { Pop-Location }
