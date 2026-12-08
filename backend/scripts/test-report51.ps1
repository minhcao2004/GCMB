param(
    [string]$AuditTestUrl = '',
    [string]$MavenRepo = (Join-Path $env:USERPROFILE '.m2/repository'),
    [string]$OutputDirectory = ''
)
$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
if ($AuditTestUrl -and $AuditTestUrl -notmatch '^jdbc:postgresql://127\.0\.0\.1:[0-9]+/gcmb_ut_audit$') {
    throw 'AuditTestUrl must point to the dedicated local gcmb_ut_audit database.'
}
if (!$OutputDirectory) {
    $OutputDirectory = Join-Path $repoRoot ('outputs/report51-junit-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
}
New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
$OutputDirectory = (Resolve-Path $OutputDirectory).Path
$mockito = Get-ChildItem (Join-Path $MavenRepo 'org/mockito/mockito-core') -Recurse -Filter 'mockito-core-*.jar' |
    Where-Object { $_.Name -notmatch '-(sources|javadoc)\.jar$' } |
    Sort-Object { [version]$_.Directory.Name } -Descending | Select-Object -First 1
if (!$mockito) { throw 'Mockito dependency is missing; resolve backend Maven dependencies first.' }
$maven = Get-Command mvn.cmd -ErrorAction SilentlyContinue
$executable = if ($maven) { $maven.Source } else { Join-Path $repoRoot 'backend/mvnw.cmd' }
$arguments = @('-B', '-ntp', '-f', (Join-Path $repoRoot 'backend/pom.xml'),
    "-Dmaven.repo.local=$MavenRepo", "-DargLine=-javaagent:$($mockito.FullName)")
if ($AuditTestUrl) { $arguments += "-Dgcmb.audit.test.url=$AuditTestUrl" }
$arguments += 'test'
$started = Get-Date
& $executable @arguments 2>&1 | Tee-Object -FilePath (Join-Path $OutputDirectory 'maven-test.log')
$testExitCode = $LASTEXITCODE
$reports = Join-Path $OutputDirectory 'surefire-reports'
New-Item -ItemType Directory -Path $reports -Force | Out-Null
Get-ChildItem (Join-Path $repoRoot 'backend/target/surefire-reports') -Filter 'TEST-*.xml' |
    Where-Object { $_.LastWriteTime -ge $started } | Copy-Item -Destination $reports
$testExitCode | Set-Content (Join-Path $OutputDirectory 'exit-code.txt')
Write-Host "JUnit evidence: $OutputDirectory"
exit $testExitCode
