param(
    [switch] $Reference,
    [switch] $Offline,
    [string] $Maven
)

$ErrorActionPreference = 'Stop'
$backend = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$lab = Join-Path $backend 'target/schema39-lab'
$database = if ($Reference) { 'gcmb_schema39_reference' } else { 'gcmb_schema39' }
$apiPort = if ($Reference) { 18040 } else { 18039 }
$psql = 'C:/Program Files/PostgreSQL/18/bin/psql.exe'
$dataDir = & $psql -X -w -qAt -h 127.0.0.1 -p 55439 -U gcmb_lab -d $database -c 'SHOW data_directory'
if ($LASTEXITCODE -ne 0 -or $dataDir.Replace('\','/') -notlike '*/schema39-lab/pgdata') {
    throw 'Start the dedicated schema39 cluster on 127.0.0.1:55439 before launching the lab backend.'
}

$env:AWS_ACCESS_KEY_ID = 'schema39-local'
$env:AWS_SECRET_ACCESS_KEY = 'schema39-local-only'
$env:AWS_SESSION_TOKEN = ''
$env:AWS_REQUEST_CHECKSUM_CALCULATION = 'when_required'
$env:AWS_RESPONSE_CHECKSUM_VALIDATION = 'when_required'
$env:GCMB_AI_ENABLED = 'false'
$env:SEPAY_BANK = 'LABBANK'
$env:SEPAY_ACCOUNT_NUMBER = '9039000000'
$env:SEPAY_ACCOUNT_HOLDER = 'GCMB SCHEMA39 LAB'
$env:SEPAY_WEBHOOK_KEY = 'schema39-local-webhook'

$env:SPRING_APPLICATION_JSON = @{
    server = @{ address = '127.0.0.1'; port = $apiPort }
    spring = @{
        datasource = @{ url = "jdbc:postgresql://127.0.0.1:55439/$database"; username = 'gcmb_lab'; password = 'lab-only' }
        profiles = @{ active = 'dev' }
        flyway = @{
            enabled = $true; 'validate-on-migrate' = $true; 'out-of-order' = $false
            locations = @('filesystem:src/main/resources/db/migration', 'filesystem:src/main/resources/db/migration-equipment-first', 'filesystem:src/main/resources/db/migration-checkout-first', 'filesystem:src/main/resources/db/migration-wide39')
        }
        devtools = @{ restart = @{ enabled = $false }; livereload = @{ enabled = $false } }
        config = @{ import = '' }
        mail = @{ host = '127.0.0.1'; port = 1; username = ''; password = '' }
    }
    gcmb = @{
        auth = @{ 'secure-cookie' = $false; 'frontend-origin' = "http://127.0.0.1:$apiPort"; 'mail-from' = '' }
        cloudinary = @{ enabled = $false }
        attachments = @{
            'storage-dir' = (Join-Path $lab "attachments-$apiPort")
            s3 = @{ bucket = "schema39-$apiPort"; endpoint = 'http://127.0.0.1:19139'; 'path-style' = $true }
        }
    }
} | ConvertTo-Json -Depth 8 -Compress

if (-not $Maven) { $Maven = Join-Path $backend 'mvnw.cmd' }
$mavenArguments = @('-DskipTests', 'spring-boot:run')
if ($Offline) { $mavenArguments = @('-o') + $mavenArguments }
Push-Location $backend
try {
    & $Maven @mavenArguments
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
} finally {
    Pop-Location
}
