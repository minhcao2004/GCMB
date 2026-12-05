# Read-only ownership check. Never kills a process or prints its environment.
$ErrorActionPreference = 'Stop'
$backendPath = [IO.Path]::GetFullPath($env:GCMB_CHECK_BACKEND).Replace('/','\') + '\'
$frontendPath = [IO.Path]::GetFullPath($env:GCMB_CHECK_FRONTEND).Replace('/','\') + '\'
$result = @{}
foreach ($portNumber in @(8080,3000)) {
    $listener = Get-NetTCPConnection -LocalPort $portNumber -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
    $owned = $false
    if ($listener) {
        $owner = Get-CimInstance Win32_Process -Filter ('ProcessId = ' + $listener.OwningProcess)
        $command = ([string]$owner.CommandLine).Replace('/','\')
        if ($portNumber -eq 8080) {
            $owned = $owner.Name -eq 'java.exe' -and $command.Contains('com.gcmb.backend.BackendApplication') -and $command.IndexOf($backendPath,[StringComparison]::OrdinalIgnoreCase) -ge 0
        } else {
            $owned = $owner.Name -eq 'node.exe' -and $command.Contains('react-scripts') -and $command.IndexOf($frontendPath,[StringComparison]::OrdinalIgnoreCase) -ge 0
        }
    }
    $result[[string]$portNumber] = $owned
}
$result | ConvertTo-Json -Compress
