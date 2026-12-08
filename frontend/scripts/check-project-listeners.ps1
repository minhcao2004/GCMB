param(
    [Parameter(Mandatory = $true)][string]$BackendDirectory,
    [Parameter(Mandatory = $true)][string]$FrontendDirectory
)

$ErrorActionPreference = 'Stop'
$backendArgs = [IO.Path]::Combine($BackendDirectory, 'target', 'dev-tmp') + '\'
$frontendScript = [IO.Path]::Combine($FrontendDirectory, 'node_modules', 'react-scripts', 'scripts', 'start.js')

function Test-ProjectListener($Port, $ProcessName, $ExpectedPath, $MainClass) {
    $listener = Get-NetTCPConnection -LocalAddress '127.0.0.1' -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
    if (@($listener).Count -ne 1) { return $false }

    $process = Get-CimInstance Win32_Process -Filter ('ProcessId = ' + $listener.OwningProcess)
    $command = ([string]$process.CommandLine).Replace('/', '\')
    if ($process.Name -ne $ProcessName -or $command.IndexOf($ExpectedPath, [StringComparison]::OrdinalIgnoreCase) -lt 0) {
        return $false
    }
    return (-not $MainClass -or $command -match ('\s' + [Regex]::Escape($MainClass) + '(\s|$)'))
}

@{
    backend = Test-ProjectListener 8080 'java.exe' $backendArgs 'com.gcmb.backend.BackendApplication'
    frontend = Test-ProjectListener 3000 'node.exe' $frontendScript
} | ConvertTo-Json -Compress
