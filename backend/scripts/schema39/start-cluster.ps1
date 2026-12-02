param(
    [switch] $CloneReference,
    [string] $PostgresBin = 'C:/Program Files/PostgreSQL/18/bin'
)

$ErrorActionPreference = 'Stop'
$backend = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$lab = Join-Path $backend 'target/schema39-lab'
$dataDir = Join-Path $lab 'pgdata'
$connection = @('-h', '127.0.0.1', '-p', '55439', '-U', 'gcmb_lab', '-w')
New-Item -ItemType Directory -Path $lab -Force | Out-Null

if (-not (Test-Path -LiteralPath (Join-Path $dataDir 'PG_VERSION'))) {
    & "$PostgresBin/initdb.exe" -D $dataDir -U gcmb_lab -A trust -E UTF8 --locale=C
    if ($LASTEXITCODE -ne 0) { throw 'Unable to initialize the schema39 cluster.' }
}

& "$PostgresBin/pg_isready.exe" -q -h 127.0.0.1 -p 55439 -t 1
if ($LASTEXITCODE -ne 0) {
    $process = Start-Process -FilePath "$PostgresBin/postgres.exe" `
        -ArgumentList '-D', ('"' + $dataDir + '"'), '-h', '127.0.0.1', '-p', '55439' -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $lab 'postgres.out.log') `
        -RedirectStandardError (Join-Path $lab 'postgres.err.log') -PassThru
    for ($attempt = 0; $attempt -lt 30; $attempt++) {
        & "$PostgresBin/pg_isready.exe" -q -h 127.0.0.1 -p 55439 -t 1
        if ($LASTEXITCODE -eq 0 -or $process.HasExited) { break }
        Start-Sleep -Milliseconds 200
    }
}

$actualDataDir = & "$PostgresBin/psql.exe" -X -qAt @connection -d postgres -c 'SHOW data_directory'
if ($LASTEXITCODE -ne 0 -or $actualDataDir.Replace('\','/') -ne $dataDir.Replace('\','/')) {
    throw 'Port 55439 must belong to this workspace schema39 cluster.'
}

$existing = & "$PostgresBin/psql.exe" -X -qAt @connection -d postgres `
    -c "SELECT datname FROM pg_database WHERE datname IN ('gcmb_schema39', 'gcmb_schema39_reference')"
if ($LASTEXITCODE -ne 0) { throw 'Cannot verify lab database names.' }
if ($existing -notcontains 'gcmb_schema39') {
    & "$PostgresBin/createdb.exe" @connection gcmb_schema39
    if ($LASTEXITCODE -ne 0) { throw 'Cannot create gcmb_schema39.' }
}

if ($CloneReference -and $existing -notcontains 'gcmb_schema39_reference') {
    $sourceCount = & "$PostgresBin/psql.exe" -X -qAt @connection -d gcmb_schema39 `
        -c "SELECT count(*) FROM pg_tables WHERE schemaname='gcmb'"
    if ($LASTEXITCODE -ne 0 -or $sourceCount -ne '112') {
        throw 'Start the lab backend to apply V83 before cloning the 112-table reference.'
    }
    $archive = Join-Path $lab 'v83-seed.dump'
    & "$PostgresBin/pg_dump.exe" @connection -d gcmb_schema39 -Fc -f $archive
    if ($LASTEXITCODE -ne 0) { throw 'Cannot back up the lab seed.' }
    & "$PostgresBin/createdb.exe" @connection gcmb_schema39_reference
    if ($LASTEXITCODE -ne 0) { throw 'Cannot create the lab reference.' }
    & "$PostgresBin/pg_restore.exe" @connection -d gcmb_schema39_reference --exit-on-error `
        --single-transaction $archive
    if ($LASTEXITCODE -ne 0) { throw 'Cannot restore the lab reference.' }
}

Write-Output 'Schema39 cluster is ready on 127.0.0.1:55439.'
