$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $PSScriptRoot
$pidFile = Join-Path $projectRoot '.cache\rbp-booking.pid'

if (-not (Test-Path $pidFile)) {
    Write-Host 'No managed Restful Booker process is running.'
    exit 0
}

$processId = [int](Get-Content $pidFile -Raw)
$process = Get-Process -Id $processId -ErrorAction SilentlyContinue
if ($process) {
    Stop-Process -Id $processId
    $process.WaitForExit(10000)
    Write-Host "Stopped Restful Booker process PID $processId."
} else {
    Write-Host "Restful Booker process PID $processId was already stopped."
}

Remove-Item -LiteralPath $pidFile
