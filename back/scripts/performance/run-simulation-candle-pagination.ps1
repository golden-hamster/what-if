param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("offset", "keyset")]
    [string]$Strategy,

    [Parameter(Mandatory = $true)]
    [string]$DataFile,

    [int]$RunNumber = 1,
    [int]$PageSize = 500,
    [int]$PageDepthDays = 100,
    [int]$RampStartRate = 1,
    [double]$RateIncreasePerSecond = 2,
    [int]$WindowSeconds = 5,
    [int]$ConsecutiveSaturationWindows = 2,
    [double]$MinimumDetectionRate = 10,
    [double]$MinimumThroughputRatio = 0.9,
    [double]$FailureRateThreshold = 0.01,
    [double]$P95Multiplier = 2,
    [int]$PostSaturationSeconds = 20,
    [int]$WarmupRate = 5,
    [int]$WarmupDurationSeconds = 20,
    [int]$SafetyMaxRate = 1000,
    [int]$SafetyMaxDurationSeconds = 600,
    [int]$PreAllocatedVUs = 200,
    [int]$MaxVUs = 1000,
    [double]$BaselineP95Ms = 0,
    [switch]$SkipDashboard,
    [string]$BaseUrl = "http://localhost:8080",
    [string]$AppContainer = "whatif-performance-app",
    [string]$DbContainer = "whatif-performance-mysql"
)

$ErrorActionPreference = "Stop"

function Get-Percentile {
    param(
        [System.Collections.Generic.List[double]]$Values,
        [double]$Percentile
    )

    if ($Values.Count -eq 0) {
        return 0.0
    }

    $ordered = @($Values.ToArray() | Sort-Object)
    $index = [Math]::Max(0, [Math]::Ceiling($ordered.Count * $Percentile) - 1)
    return [double]$ordered[$index]
}

function Read-AppendedLines {
    param(
        [string]$Path,
        [long]$Offset,
        [string]$Carry
    )

    if (-not (Test-Path $Path)) {
        return [pscustomobject]@{
            Offset = $Offset
            Carry = $Carry
            Lines = @()
        }
    }

    $stream = [System.IO.File]::Open($Path, "Open", "Read", "ReadWrite")
    try {
        if ($stream.Length -le $Offset) {
            return [pscustomobject]@{
                Offset = $Offset
                Carry = $Carry
                Lines = @()
            }
        }

        $stream.Seek($Offset, [System.IO.SeekOrigin]::Begin) | Out-Null
        $buffer = [byte[]]::new([int]($stream.Length - $Offset))
        $read = $stream.Read($buffer, 0, $buffer.Length)
        $text = $Carry + [System.Text.Encoding]::UTF8.GetString($buffer, 0, $read)
        $parts = $text -split "`n"
        $completeLines = if ($parts.Length -gt 1) { @($parts[0..($parts.Length - 2)]) } else { @() }

        return [pscustomobject]@{
            Offset = $Offset + $read
            Carry = $parts[-1]
            Lines = $completeLines
        }
    } finally {
        $stream.Dispose()
    }
}

function Add-MetricLines {
    param(
        [string[]]$Lines,
        [hashtable]$Windows,
        [ref]$LoadStartedAt,
        [int]$WindowSizeSeconds
    )

    foreach ($line in $Lines) {
        $trimmed = $line.Trim()
        if ([string]::IsNullOrWhiteSpace($trimmed)) {
            continue
        }

        try {
            $metricPoint = $trimmed | ConvertFrom-Json
        } catch {
            continue
        }
        if ($metricPoint.type -ne "Point") {
            continue
        }

        $metricName = [string]$metricPoint.metric
        if ($metricName -notin @("http_reqs", "http_req_duration", "pagination_failure", "dropped_iterations")) {
            continue
        }

        $pointTime = [datetimeoffset]::Parse(
            [string]$metricPoint.data.time,
            [System.Globalization.CultureInfo]::InvariantCulture
        )
        if ($null -eq $LoadStartedAt.Value) {
            if ($metricName -ne "http_reqs") {
                continue
            }
            $LoadStartedAt.Value = $pointTime
        }

        $elapsedSeconds = ($pointTime - $LoadStartedAt.Value).TotalSeconds
        if ($elapsedSeconds -lt 0) {
            continue
        }

        $windowIndex = [int][Math]::Floor($elapsedSeconds / $WindowSizeSeconds)
        if (-not $Windows.ContainsKey($windowIndex)) {
            $Windows[$windowIndex] = @{
                RequestCount = 0.0
                FailureCount = 0.0
                DroppedCount = 0.0
                Durations = [System.Collections.Generic.List[double]]::new()
            }
        }

        $window = $Windows[$windowIndex]
        $value = [double]$metricPoint.data.value
        switch ($metricName) {
            "http_reqs" { $window.RequestCount += $value }
            "http_req_duration" { $window.Durations.Add($value) }
            "pagination_failure" { $window.FailureCount += $value }
            "dropped_iterations" { $window.DroppedCount += $value }
        }
    }
}

function Stop-K6Test {
    param([string]$Address)

    $body = @{
        data = @{
            type = "status"
            id = "default"
            attributes = @{
                stopped = $true
            }
        }
    } | ConvertTo-Json -Depth 5

    Invoke-RestMethod `
        -Method Patch `
        -Uri "http://$Address/v1/status" `
        -ContentType "application/json" `
        -Body $body | Out-Null
}

if ($RateIncreasePerSecond -le 0) {
    throw "RateIncreasePerSecond must be greater than zero."
}
if ($SafetyMaxRate -le $RampStartRate) {
    throw "SafetyMaxRate must be greater than RampStartRate."
}
if ($WindowSeconds -le 0 -or $ConsecutiveSaturationWindows -le 0) {
    throw "WindowSeconds and ConsecutiveSaturationWindows must be greater than zero."
}

$DbPassword = $env:PERF_DB_ROOT_PASSWORD
if ([string]::IsNullOrWhiteSpace($DbPassword)) {
    throw "PERF_DB_ROOT_PASSWORD is required."
}

$repositoryRoot = Resolve-Path (Join-Path $PSScriptRoot "..\..\..")
$benchmarkRoot = Join-Path $repositoryRoot "back\.agents\reports\issue-124-simulation-candle-keyset\offset-vs-keyset"
$resultDirectory = Join-Path $benchmarkRoot "ramp\$Strategy"
New-Item -ItemType Directory -Force -Path $resultDirectory | Out-Null

if ($BaselineP95Ms -le 0) {
    $measurementPath = Join-Path $benchmarkRoot "single-user\$Strategy-measurements.json"
    if (-not (Test-Path $measurementPath)) {
        throw "Baseline measurement is missing: $measurementPath"
    }

    $measurements = Get-Content -Raw $measurementPath | ConvertFrom-Json
    $measurement = $measurements |
        Where-Object { $_.depthDays -eq $PageDepthDays } |
        Select-Object -First 1
    if ($null -eq $measurement) {
        throw "No $PageDepthDays-day baseline measurement exists in $measurementPath"
    }
    $BaselineP95Ms = [double]$measurement.p95Ms
}

$secondsToRateLimit = [Math]::Ceiling(($SafetyMaxRate - $RampStartRate) / $RateIncreasePerSecond)
$rampDurationSeconds = [int][Math]::Min($secondsToRateLimit, $SafetyMaxDurationSeconds)
$rampTargetRate = [int][Math]::Floor(
    [Math]::Min($SafetyMaxRate, $RampStartRate + ($RateIncreasePerSecond * $rampDurationSeconds))
)
$rampDuration = "${rampDurationSeconds}s"

$resultName = "adaptive-ramp-${PageDepthDays}-days-run-$RunNumber"
$htmlPath = Join-Path $resultDirectory "$resultName.html"
$summaryPath = Join-Path $resultDirectory "$resultName-summary.json"
$rawWorkingPath = Join-Path $resultDirectory "$resultName-raw.json"
$rawPath = Join-Path $resultDirectory "$resultName-raw.json.gz"
$windowPath = Join-Path $resultDirectory "$resultName-windows.csv"
$saturationPath = Join-Path $resultDirectory "$resultName-saturation.json"
$dbStatsPath = Join-Path $resultDirectory "$resultName-db-statements.csv"
$containerStatsPath = Join-Path $resultDirectory "$resultName-container-stats.ndjson"
$metadataPath = Join-Path $resultDirectory "$resultName-metadata.json"
$consolePath = Join-Path $resultDirectory "$resultName-console.log"
$consoleErrorPath = Join-Path $resultDirectory "$resultName-console-error.log"
$scriptPath = Join-Path $PSScriptRoot "simulation-candle-pagination.js"
$k6Path = "C:\Program Files\k6\k6.exe"
if (-not (Test-Path $k6Path)) {
    $k6Path = (Get-Command k6 -ErrorAction Stop).Source
}

Remove-Item $rawWorkingPath, $rawPath, $htmlPath, $summaryPath, $windowPath, $saturationPath, `
    $dbStatsPath, $containerStatsPath, $metadataPath, $consolePath, $consoleErrorPath `
    -Force -ErrorAction SilentlyContinue

$dockerPath = (Get-Command docker -ErrorAction Stop).Source
$env:BASE_URL = $BaseUrl
$env:DATA_FILE = (Resolve-Path $DataFile).Path
$env:STRATEGY = $Strategy
$env:PAGE_SIZE = $PageSize
$env:PAGE_DEPTH_DAYS = $PageDepthDays
$env:RAMP_START_RATE = $WarmupRate
$env:RAMP_TARGET_RATE = $WarmupRate
$env:RAMP_DURATION = "${WarmupDurationSeconds}s"
$env:PRE_ALLOCATED_VUS = [Math]::Max(10, $WarmupRate)
$env:MAX_VUS = [Math]::Max(20, $WarmupRate * 2)
$env:SUMMARY_PATH = ""
Remove-Item Env:K6_WEB_DASHBOARD -ErrorAction SilentlyContinue
Remove-Item Env:K6_WEB_DASHBOARD_PORT -ErrorAction SilentlyContinue
Remove-Item Env:K6_WEB_DASHBOARD_PERIOD -ErrorAction SilentlyContinue
Remove-Item Env:K6_WEB_DASHBOARD_EXPORT -ErrorAction SilentlyContinue

Write-Host "Warmup started: $WarmupRate RPS for $WarmupDurationSeconds seconds"
& $k6Path run --quiet $scriptPath
if ($LASTEXITCODE -ne 0) {
    throw "k6 warmup exited with code $LASTEXITCODE."
}

& docker exec --env "MYSQL_PWD=$DbPassword" $DbContainer `
    mysql --user=root --database=performance_schema `
    --execute="TRUNCATE TABLE events_statements_summary_by_digest;"
if ($LASTEXITCODE -ne 0) {
    throw "Failed to reset MySQL statement metrics."
}

$statsJob = Start-Job -ArgumentList $dockerPath, $AppContainer, $DbContainer -ScriptBlock {
    param($DockerPath, $AppContainer, $DbContainer)

    while ($true) {
        $capturedAt = [datetime]::UtcNow.ToString("o")
        $lines = & $DockerPath stats --no-stream --format "{{json .}}" $AppContainer $DbContainer
        foreach ($line in $lines) {
            [pscustomobject]@{
                capturedAt = $capturedAt
                stats = $line | ConvertFrom-Json
            } | ConvertTo-Json -Compress -Depth 5
        }
        Start-Sleep -Seconds 1
    }
}

$portListener = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback, 0)
$portListener.Start()
$k6ApiPort = ([System.Net.IPEndPoint]$portListener.LocalEndpoint).Port
$portListener.Stop()
$k6Address = "127.0.0.1:$k6ApiPort"

$env:RAMP_START_RATE = $RampStartRate
$env:RAMP_TARGET_RATE = $rampTargetRate
$env:RAMP_DURATION = $rampDuration
$env:PRE_ALLOCATED_VUS = $PreAllocatedVUs
$env:MAX_VUS = $MaxVUs
$env:SUMMARY_PATH = $summaryPath
if ($SkipDashboard) {
    Remove-Item Env:K6_WEB_DASHBOARD -ErrorAction SilentlyContinue
    Remove-Item Env:K6_WEB_DASHBOARD_PORT -ErrorAction SilentlyContinue
    Remove-Item Env:K6_WEB_DASHBOARD_PERIOD -ErrorAction SilentlyContinue
    Remove-Item Env:K6_WEB_DASHBOARD_EXPORT -ErrorAction SilentlyContinue
} else {
    $env:K6_WEB_DASHBOARD = "true"
    $env:K6_WEB_DASHBOARD_PORT = "-1"
    $env:K6_WEB_DASHBOARD_PERIOD = "1s"
    $env:K6_WEB_DASHBOARD_EXPORT = $htmlPath
}

$startedAt = [datetime]::UtcNow

$process = $null
$terminationReason = "k6-exited"
$pendingSaturation = $null
$saturationDetected = $null
$rejectedSaturationCandidates = [System.Collections.Generic.List[object]]::new()
$stopRequested = $false
$stopAt = $null
$confirmationHealthyWindows = 0
$lastWindowIsSaturationCandidate = $false
$windows = @{}
$windowRows = [System.Collections.Generic.List[object]]::new()
$loadStartedAt = $null
$rawOffset = 0L
$rawCarry = ""
$nextWindowIndex = 0
$consecutiveSaturationCount = 0

try {
    $arguments = @(
        "run",
        "--address=$k6Address",
        "--out", "json=$rawWorkingPath",
        $scriptPath
    )
    $process = Start-Process `
        -FilePath $k6Path `
        -ArgumentList $arguments `
        -PassThru `
        -NoNewWindow `
        -RedirectStandardOutput $consolePath `
        -RedirectStandardError $consoleErrorPath

    Write-Host "Adaptive ramp started: $Strategy, $PageDepthDays days ago, +$RateIncreasePerSecond RPS/s"
    Write-Host "Safety limits: $rampTargetRate RPS or $rampDuration"

    while (-not $process.HasExited) {
        $readResult = Read-AppendedLines -Path $rawWorkingPath -Offset $rawOffset -Carry $rawCarry
        $rawOffset = $readResult.Offset
        $rawCarry = $readResult.Carry
        Add-MetricLines `
            -Lines $readResult.Lines `
            -Windows $windows `
            -LoadStartedAt ([ref]$loadStartedAt) `
            -WindowSizeSeconds $WindowSeconds

        if ($null -ne $loadStartedAt) {
            $elapsedSeconds = ([datetimeoffset]::UtcNow - $loadStartedAt.ToUniversalTime()).TotalSeconds
            while ($elapsedSeconds -ge ((($nextWindowIndex + 1) * $WindowSeconds) + 1)) {
                $window = if ($windows.ContainsKey($nextWindowIndex)) {
                    $windows[$nextWindowIndex]
                } else {
                    @{
                        RequestCount = 0.0
                        FailureCount = 0.0
                        DroppedCount = 0.0
                        Durations = [System.Collections.Generic.List[double]]::new()
                    }
                }

                $windowStartSeconds = $nextWindowIndex * $WindowSeconds
                $windowEndSeconds = ($nextWindowIndex + 1) * $WindowSeconds
                $targetStartRps = [Math]::Min(
                    $rampTargetRate,
                    $RampStartRate + ($RateIncreasePerSecond * $windowStartSeconds)
                )
                $targetEndRps = [Math]::Min(
                    $rampTargetRate,
                    $RampStartRate + ($RateIncreasePerSecond * $windowEndSeconds)
                )
                $targetRps = ($targetStartRps + $targetEndRps) / 2
                $actualRps = $window.RequestCount / $WindowSeconds
                $throughputRatio = if ($targetRps -gt 0) { $actualRps / $targetRps } else { 0.0 }
                $failureRate = if ($window.RequestCount -gt 0) {
                    $window.FailureCount / $window.RequestCount
                } else {
                    0.0
                }
                $p95Ms = Get-Percentile -Values $window.Durations -Percentile 0.95

                $reasons = [System.Collections.Generic.List[string]]::new()
                if ($targetRps -ge $MinimumDetectionRate) {
                    if ($throughputRatio -lt $MinimumThroughputRatio) {
                        $reasons.Add("throughput-below-target")
                    }
                    if ($failureRate -ge $FailureRateThreshold) {
                        $reasons.Add("failure-rate")
                    }
                    if ($window.DroppedCount -gt 0) {
                        $reasons.Add("dropped-iterations")
                    }
                    if ($p95Ms -ge ($BaselineP95Ms * $P95Multiplier)) {
                        $reasons.Add("p95-increase")
                    }
                }

                $isSaturationCandidate = $reasons.Count -gt 0
                if ($isSaturationCandidate) {
                    $consecutiveSaturationCount++
                } else {
                    $consecutiveSaturationCount = 0
                }

                $windowRow = [pscustomobject]@{
                    window = $nextWindowIndex
                    elapsedStartSeconds = $windowStartSeconds
                    elapsedEndSeconds = $windowEndSeconds
                    targetRps = [Math]::Round($targetRps, 3)
                    actualRps = [Math]::Round($actualRps, 3)
                    throughputRatio = [Math]::Round($throughputRatio, 4)
                    p95Ms = [Math]::Round($p95Ms, 3)
                    failureRate = [Math]::Round($failureRate, 4)
                    droppedIterations = [Math]::Round($window.DroppedCount, 0)
                    saturationCandidate = $isSaturationCandidate
                    reasons = ($reasons -join "|")
                }
                $windowRows.Add($windowRow)

                Write-Host ((
                    "Window {0}: target={1:N1} actual={2:N1} p95={3:N1}ms failures={4:P1} dropped={5} {6}" -f
                    $nextWindowIndex,
                    $targetRps,
                    $actualRps,
                    $p95Ms,
                    $failureRate,
                    $window.DroppedCount,
                    $(if ($isSaturationCandidate) { "SATURATION-CANDIDATE" } else { "healthy" })
                ))

                $lastWindowIsSaturationCandidate = $isSaturationCandidate
                if ($null -ne $pendingSaturation) {
                    if ($isSaturationCandidate) {
                        $pendingSaturation.confirmationCandidateWindows++
                        $confirmationHealthyWindows = 0
                    } else {
                        $pendingSaturation.confirmationHealthyWindows++
                        $confirmationHealthyWindows++
                    }

                    if ($confirmationHealthyWindows -ge $ConsecutiveSaturationWindows) {
                        $rejectedSaturationCandidates.Add([pscustomobject]@{
                            detectedAt = $pendingSaturation.detectedAt
                            firstSaturationWindow = $pendingSaturation.firstSaturationWindow
                            detectedWindow = $pendingSaturation.detectedWindow
                            detectedTargetRps = $pendingSaturation.detectedTargetRps
                            detectedActualRps = $pendingSaturation.detectedActualRps
                            reasons = $pendingSaturation.reasons
                            rejectedAtWindow = $nextWindowIndex
                            rejectionReason = "performance-recovered"
                        })
                        Write-Host "Saturation candidate near $($pendingSaturation.detectedTargetRps) RPS was rejected because performance recovered."
                        $pendingSaturation = $null
                        $stopAt = $null
                        $confirmationHealthyWindows = 0
                        $consecutiveSaturationCount = 0
                    }
                }

                if (
                    $null -eq $pendingSaturation -and
                    $null -eq $saturationDetected -and
                    $consecutiveSaturationCount -ge $ConsecutiveSaturationWindows
                ) {
                    $firstCandidateIndex = $windowRows.Count - $ConsecutiveSaturationWindows
                    $firstCandidate = $windowRows[$firstCandidateIndex]
                    $pendingSaturation = [pscustomobject]@{
                        detectedAt = [datetime]::UtcNow.ToString("o")
                        firstSaturationWindow = $firstCandidate.window
                        detectedWindow = $nextWindowIndex
                        detectedTargetRps = $firstCandidate.targetRps
                        detectedActualRps = $firstCandidate.actualRps
                        reasons = $firstCandidate.reasons
                        confirmationCandidateWindows = 0
                        confirmationHealthyWindows = 0
                    }
                    $confirmationHealthyWindows = 0
                    $stopAt = [datetime]::UtcNow.AddSeconds($PostSaturationSeconds)
                    Write-Host "Saturation candidate detected near $($firstCandidate.targetRps) RPS. Confirming for $PostSaturationSeconds seconds."
                }

                $nextWindowIndex++
            }
        }

        if (
            $null -ne $pendingSaturation -and
            $null -ne $stopAt -and
            [datetime]::UtcNow -ge $stopAt -and
            $lastWindowIsSaturationCandidate -and
            -not $stopRequested
        ) {
            $saturationDetected = [pscustomobject]@{
                detectedAt = $pendingSaturation.detectedAt
                confirmedAt = [datetime]::UtcNow.ToString("o")
                firstSaturationWindow = $pendingSaturation.firstSaturationWindow
                detectedWindow = $pendingSaturation.detectedWindow
                detectedTargetRps = $pendingSaturation.detectedTargetRps
                detectedActualRps = $pendingSaturation.detectedActualRps
                reasons = $pendingSaturation.reasons
                confirmationCandidateWindows = $pendingSaturation.confirmationCandidateWindows
                confirmationHealthyWindows = $pendingSaturation.confirmationHealthyWindows
            }
            Stop-K6Test -Address $k6Address
            $stopRequested = $true
            $terminationReason = "saturation-confirmed"
            Write-Host "Saturation confirmation completed. Stopping k6."
        }

        Start-Sleep -Milliseconds 500
    }

    $process.WaitForExit()
    $k6ExitCode = $process.ExitCode
    if ($null -eq $saturationDetected -and $k6ExitCode -eq 0) {
        $terminationReason = "safety-limit-reached"
    }
} finally {
    if ($null -ne $process -and -not $process.HasExited) {
        try {
            Stop-K6Test -Address $k6Address
            $process.WaitForExit(10000) | Out-Null
        } catch {
            Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue
        }
    }

    Stop-Job $statsJob -ErrorAction SilentlyContinue
    Receive-Job $statsJob -ErrorAction SilentlyContinue | Set-Content -Encoding UTF8 $containerStatsPath
    Remove-Job $statsJob -Force -ErrorAction SilentlyContinue
}

$windowRows | Export-Csv -NoTypeInformation -Encoding UTF8 $windowPath

$saturationResult = [pscustomobject]@{
    strategy = $Strategy
    pageDepthDays = $PageDepthDays
    status = $terminationReason
    baselineP95Ms = $BaselineP95Ms
    p95ThresholdMs = [Math]::Round($BaselineP95Ms * $P95Multiplier, 3)
    minimumThroughputRatio = $MinimumThroughputRatio
    failureRateThreshold = $FailureRateThreshold
    windowSeconds = $WindowSeconds
    consecutiveSaturationWindows = $ConsecutiveSaturationWindows
    postSaturationSeconds = $PostSaturationSeconds
    saturation = $saturationDetected
    rejectedCandidates = $rejectedSaturationCandidates
}
$utf8WithoutBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText(
    $saturationPath,
    ($saturationResult | ConvertTo-Json -Depth 8),
    $utf8WithoutBom
)

if (Test-Path $rawWorkingPath) {
    $source = [System.IO.File]::OpenRead($rawWorkingPath)
    $target = [System.IO.File]::Create($rawPath)
    try {
        $gzip = [System.IO.Compression.GZipStream]::new(
            $target,
            [System.IO.Compression.CompressionLevel]::Optimal,
            $true
        )
        try {
            $source.CopyTo($gzip)
        } finally {
            $gzip.Dispose()
        }
    } finally {
        $source.Dispose()
        $target.Dispose()
    }
    Remove-Item $rawWorkingPath -Force
}

$statementSql = @'
SELECT
    DIGEST_TEXT,
    COUNT_STAR,
    ROUND(SUM_TIMER_WAIT / 1000000000, 3) AS TOTAL_MS,
    ROUND(AVG_TIMER_WAIT / 1000000000, 3) AS AVG_MS,
    SUM_ROWS_EXAMINED
FROM events_statements_summary_by_digest
WHERE SCHEMA_NAME = 'whatif'
ORDER BY SUM_TIMER_WAIT DESC
LIMIT 100;
'@
$statementLines = & docker exec --env "MYSQL_PWD=$DbPassword" $DbContainer `
    mysql --user=root --database=performance_schema --batch --raw "--execute=$statementSql"
if ($LASTEXITCODE -ne 0) {
    throw "Failed to collect MySQL statement metrics."
}
$statementLines | ConvertFrom-Csv -Delimiter "`t" | Export-Csv -NoTypeInformation -Encoding UTF8 $dbStatsPath

$metadata = [pscustomobject]@{
    strategy = $Strategy
    pageSize = $PageSize
    pageDepthDays = $PageDepthDays
    rampStartRate = $RampStartRate
    rateIncreasePerSecond = $RateIncreasePerSecond
    warmupRate = $WarmupRate
    warmupDurationSeconds = $WarmupDurationSeconds
    safetyMaxRate = $SafetyMaxRate
    safetyMaxDurationSeconds = $SafetyMaxDurationSeconds
    calculatedRampTargetRate = $rampTargetRate
    calculatedRampDuration = $rampDuration
    preAllocatedVUs = $PreAllocatedVUs
    maxVUs = $MaxVUs
    startedAt = $startedAt.ToString("o")
    finishedAt = [datetime]::UtcNow.ToString("o")
    terminationReason = $terminationReason
    appImage = (& docker inspect --format "{{.Config.Image}}" $AppContainer)
}
[System.IO.File]::WriteAllText(
    $metadataPath,
    ($metadata | ConvertTo-Json -Depth 5),
    $utf8WithoutBom
)

if ($k6ExitCode -ne 0 -and $terminationReason -ne "saturation-confirmed") {
    throw "k6 exited with code $k6ExitCode. See $consoleErrorPath"
}

Write-Output "Saved $Strategy adaptive ramp artifacts to $resultDirectory"
