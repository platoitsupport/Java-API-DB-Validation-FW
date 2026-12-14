$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $PSScriptRoot
$cacheRoot = Join-Path $projectRoot '.cache'
$rbpRoot = Join-Path $cacheRoot 'restful-booker-platform'
$pidFile = Join-Path $cacheRoot 'rbp-booking.pid'
$stdoutLog = Join-Path $cacheRoot 'rbp-booking.stdout.log'
$stderrLog = Join-Path $cacheRoot 'rbp-booking.stderr.log'
$expectedCommit = '60865403c827cb880187c71d7ad03c951e8d4f2c'
$apiBaseUrl = if ($env:RBP_API_BASE_URL) { $env:RBP_API_BASE_URL.TrimEnd('/') } else { 'http://127.0.0.1:3000/booking' }
$healthUrl = "$apiBaseUrl/actuator/health"

New-Item -ItemType Directory -Force -Path $cacheRoot | Out-Null

if (Test-Path $pidFile) {
    $existingPid = [int](Get-Content $pidFile -Raw)
    if (Get-Process -Id $existingPid -ErrorAction SilentlyContinue) {
        throw "A managed Restful Booker process is already running with PID $existingPid. Stop it before starting another."
    }
    Remove-Item -LiteralPath $pidFile
}

$needsClone = -not (Test-Path $rbpRoot)
if (Test-Path $rbpRoot) {
    $actualCommit = (& git -C $rbpRoot rev-parse HEAD 2>$null).Trim()
    if ($LASTEXITCODE -ne 0) {
        Write-Host 'Removing an incomplete Restful Booker cache from an interrupted clone.'
        Remove-Item -LiteralPath $rbpRoot -Recurse -Force
        $needsClone = $true
    } elseif ($actualCommit -ne $expectedCommit) {
        throw "The cached Restful Booker checkout is not the expected pinned revision. Remove only '$rbpRoot' and rerun this script."
    }
}

if ($needsClone) {
    $cloneRoot = Join-Path $cacheRoot "restful-booker-platform-clone-$([guid]::NewGuid().ToString('N'))"
    $cloneSucceeded = $false

    for ($attempt = 1; $attempt -le 3; $attempt++) {
        Write-Host "Cloning the pinned Restful Booker source (attempt $attempt of 3)..."
        & git -c http.version=HTTP/1.1 -c http.lowSpeedLimit=1000 -c http.lowSpeedTime=60 `
            clone --quiet --branch 2.2 --depth 1 `
            https://github.com/mwinteringham/restful-booker-platform.git $cloneRoot

        if ($LASTEXITCODE -eq 0) {
            $actualCommit = (& git -C $cloneRoot rev-parse HEAD).Trim()
            if ($LASTEXITCODE -ne 0 -or $actualCommit -ne $expectedCommit) {
                Remove-Item -LiteralPath $cloneRoot -Recurse -Force -ErrorAction SilentlyContinue
                throw "Restful Booker tag 2.2 resolved to unexpected revision '$actualCommit'. Expected '$expectedCommit'."
            }

            Move-Item -LiteralPath $cloneRoot -Destination $rbpRoot
            $cloneSucceeded = $true
            break
        }

        if (Test-Path $cloneRoot) {
            Remove-Item -LiteralPath $cloneRoot -Recurse -Force
        }
        if ($attempt -lt 3) {
            $delaySeconds = 5 * $attempt
            Write-Host "Clone failed; retrying in $delaySeconds seconds."
            Start-Sleep -Seconds $delaySeconds
        }
    }

    if (-not $cloneSucceeded) {
        throw 'Failed to clone the pinned Restful Booker Platform 2.2 source after 3 attempts. Check Jenkins agent connectivity to GitHub.'
    }
}

Write-Host 'Building the pinned Restful Booker booking API module...'
& mvn -B -f (Join-Path $rbpRoot 'booking\pom.xml') '-Dmaven.test.skip=true' package
if ($LASTEXITCODE -ne 0) {
    throw 'Restful Booker booking API build failed.'
}

$jar = Get-ChildItem (Join-Path $rbpRoot 'booking\target') -Filter 'restful-booker-platform-booking-*-exec.jar' |
    Sort-Object LastWriteTime -Descending |
    Select-Object -First 1
if (-not $jar) {
    throw 'The booking API executable JAR was not created by Maven.'
}

$javaExecutable = if ($env:JAVA_HOME) {
    Join-Path $env:JAVA_HOME 'bin\java.exe'
} else {
    throw 'JAVA_HOME must point to a JDK installation.'
}
if (-not (Test-Path -LiteralPath $javaExecutable)) {
    throw "Java executable was not found at '$javaExecutable'. Check JAVA_HOME."
}

foreach ($port in @(3000, 9090)) {
    $listener = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if ($listener) {
        throw "Port $port is already in use (PID $($listener.OwningProcess)). Stop that process before starting the local booking API."
    }
}

$previousDbServer = $env:dbServer
try {
    $env:dbServer = 'true'
    $process = Start-Process -FilePath $javaExecutable `
        -ArgumentList @('-Dspring.profiles.active=dev', '-jar', "`"$($jar.FullName)`"") `
        -WorkingDirectory $jar.DirectoryName `
        -RedirectStandardOutput $stdoutLog `
        -RedirectStandardError $stderrLog `
        -PassThru
} finally {
    if ($null -eq $previousDbServer) {
        Remove-Item Env:\dbServer -ErrorAction SilentlyContinue
    } else {
        $env:dbServer = $previousDbServer
    }
}

Set-Content -LiteralPath $pidFile -Value $process.Id -NoNewline
Write-Host "Started local booking API process PID $($process.Id). Waiting for health endpoint..."

try {
    $deadline = (Get-Date).AddSeconds(90)
    $apiReady = $false
    while ((Get-Date) -lt $deadline) {
        $process.Refresh()
        if ($process.HasExited) {
            throw "Restful Booker exited before becoming ready. Check '$stderrLog' and '$stdoutLog'."
        }

        try {
            $health = Invoke-RestMethod -Uri $healthUrl -TimeoutSec 3
            if ($health.status -eq 'UP') {
                $dbPortReady = Test-NetConnection -ComputerName '127.0.0.1' -Port 9090 -InformationLevel Quiet
                if ($dbPortReady) {
                    Write-Host "Restful Booker API and H2 TCP server are ready at $apiBaseUrl."
                    $apiReady = $true
                    break
                }
            }
        } catch {
            Start-Sleep -Seconds 2
            continue
        }

        Start-Sleep -Seconds 2
    }

    if (-not $apiReady) {
        throw "Restful Booker did not expose a healthy API and H2 TCP server within 90 seconds. Check '$stderrLog' and '$stdoutLog'."
    }
} catch {
    $process.Refresh()
    if (-not $process.HasExited) {
        Stop-Process -Id $process.Id
    }
    Remove-Item -LiteralPath $pidFile -ErrorAction SilentlyContinue
    throw
}
