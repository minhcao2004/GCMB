# Start the real-data validation copy with this checkout's existing API code.
param([switch]$SampleEmailSmtpTest, [switch]$MeInvoiceSandbox, [switch]$MatBaoSandbox)

$ErrorActionPreference = 'Stop'
if (@($SampleEmailSmtpTest, $MeInvoiceSandbox, $MatBaoSandbox).Where({ $_ }).Count -gt 1) {
    throw 'Choose one invoice validation mode.'
}
$projectRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../..'))
$backend = Join-Path $projectRoot 'backend'
$readEnv = "const f=require('fs'),u=require('util');process.stdout.write(JSON.stringify(u.parseEnv(f.readFileSync(process.argv[1],'utf8'))))"
$configuration = (& node -e $readEnv (Join-Path $backend '.env')) | ConvertFrom-Json
if ($LASTEXITCODE -ne 0) { throw 'Cannot read private backend configuration.' }
if ($MeInvoiceSandbox) {
    $required = @('MEINVOICE_ACCESS_TOKEN', 'MEINVOICE_SELLER_TAX_CODE', 'MEINVOICE_SELLER_NAME', 'MEINVOICE_SELLER_ADDRESS')
    $missing = $required | Where-Object { [string]::IsNullOrWhiteSpace($configuration.$_) }
    if ($missing) { throw "MISA Sandbox configuration missing in backend/.env: $($missing -join ', ')" }
}
if ($MatBaoSandbox) {
    $required = @('MATBAO_SANDBOX_TAX_CODE', 'MATBAO_SANDBOX_USERNAME', 'MATBAO_SANDBOX_PASSWORD',
        'MATBAO_SANDBOX_RECIPIENT', 'MATBAO_SANDBOX_TEMPLATE_SERIES')
    $missing = $required | Where-Object { [string]::IsNullOrWhiteSpace($configuration.$_) }
    if ($missing) { throw "Mat Bao Sandbox configuration missing in backend/.env: $($missing -join ', ')" }
}
if (($MeInvoiceSandbox -or $MatBaoSandbox) -and $configuration.MEINVOICE_PRICING_CONFIRMED -ne 'true') {
    throw 'Provider Sandbox requires MEINVOICE_PRICING_CONFIRMED=true in backend/.env.'
}
foreach ($property in $configuration.PSObject.Properties) {
    [Environment]::SetEnvironmentVariable($property.Name, [string]$property.Value, 'Process')
}
$env:PGPASSWORD = $configuration.DB_PASSWORD
$psql = 'C:/Program Files/PostgreSQL/18/bin/psql.exe'
$actual = & $psql -X -w -qAt -h 127.0.0.1 -p 55459 -U gcmb_dev -d gcmb_schema39_validation `
    -v ON_ERROR_STOP=1 -c "SELECT json_build_object('directory',current_setting('data_directory'),'tables',(SELECT count(*) FROM pg_tables WHERE schemaname IN ('gcmb','gcmb_store')))"
if ($LASTEXITCODE -ne 0) { throw 'Validation copy is not available.' }
$identity = $actual | ConvertFrom-Json
$storeLayout = $configuration.GCMB_SCHEMA39_STORAGE_SCHEMA -eq 'gcmb_store'
$dataDirectory = Join-Path $projectRoot '.local/schema39-live/pgdata'
if ($storeLayout) {
    if (-not $configuration.GCMB_LOCAL_PGDATA) { throw 'GCMB_LOCAL_PGDATA is required for store39 validation.' }
    $dataDirectory = [System.IO.Path]::Combine($backend, $configuration.GCMB_LOCAL_PGDATA)
}
$expected = [System.IO.Path]::GetFullPath($dataDirectory)
if ([System.IO.Path]::GetFullPath($identity.directory) -ne $expected -or $identity.tables -ne 39) {
    throw 'Expected the39-table validation copy in this checkout.'
}
$env:PGPASSWORD = ''
$env:DB_URL = 'jdbc:postgresql://127.0.0.1:55459/gcmb_schema39_validation'
$env:SPRING_DATASOURCE_URL = $env:DB_URL
$env:SERVER_PORT = '18059'
$env:SERVER_ADDRESS = '127.0.0.1'
$env:SPRING_DEVTOOLS_RESTART_ENABLED = 'false'
$env:SPRING_DEVTOOLS_LIVERELOAD_ENABLED = 'false'
$env:GCMB_AI_ENABLED = 'false'
$env:MEINVOICE_ENABLED = 'true'
$env:CHECKOUT_VAT_ENABLED = 'true'
$env:MEINVOICE_MODE = if ($MeInvoiceSandbox -or $MatBaoSandbox) { 'REAL' } else { 'MOCK' }
$env:MEINVOICE_PROVIDER = if ($MatBaoSandbox) { 'MATBAO_SANDBOX' } else { 'MISA_MEINVOICE' }
if ($MatBaoSandbox) { $env:MEINVOICE_TEMPLATE_SERIES = $configuration.MATBAO_SANDBOX_TEMPLATE_SERIES }
if ($MeInvoiceSandbox -or $MatBaoSandbox) {
    # Keep higher-priority Spring overrides from redirecting the validation process.
    $env:SPRING_APPLICATION_JSON = $null
    $env:SPRING_FLYWAY_URL = $null
    $env:AUTH_SECURE_COOKIE = 'false'
}
if (-not $MeInvoiceSandbox) {
    $env:MEINVOICE_ACCESS_TOKEN = ''
}
$env:MEINVOICE_ENVIRONMENT = 'sandbox'
$env:MEINVOICE_SAMPLE_EMAIL_ENABLED = 'false'
$env:FRONTEND_ORIGIN = 'http://127.0.0.1:30059'
$env:SMTP_HOST = '127.0.0.1'
$env:SMTP_PORT = '1'
$env:SMTP_USERNAME = ''
$env:SMTP_PASSWORD = ''
if ($SampleEmailSmtpTest) {
    $env:MEINVOICE_SAMPLE_EMAIL_ENABLED = 'true'
    $env:SMTP_PORT = '18025'
    $env:SMTP_FROM = 'gcmb-validation@example.invalid'
    $env:SMTP_AUTH = 'false'
    $env:SMTP_STARTTLS = 'false'
    $env:SPRING_MAIL_HOST = $env:SMTP_HOST
    $env:SPRING_MAIL_PORT = $env:SMTP_PORT
    $env:SPRING_MAIL_USERNAME = ''
    $env:SPRING_MAIL_PASSWORD = ''
}
$storageTrack = if ($storeLayout) { 'store39' } else { 'wide39' }
$env:SPRING_FLYWAY_LOCATIONS = 'filesystem:src/main/resources/db/migration,filesystem:src/main/resources/db/migration-equipment-first,filesystem:src/main/resources/db/migration-salary-first,filesystem:src/main/resources/db/migration-' + $storageTrack
$temporary = Join-Path $projectRoot '.local/schema39-live/validation-java-tmp'
New-Item -ItemType Directory -Path $temporary -Force | Out-Null
$env:TEMP = $temporary
$env:TMP = $temporary
$env:JAVA_TOOL_OPTIONS = '-Djava.io.tmpdir="' + $temporary + '" -Dspring.devtools.restart.enabled=false'
Push-Location $backend
try { & ./mvnw.cmd -DskipTests spring-boot:run }
finally { Pop-Location }
