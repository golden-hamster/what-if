param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("before", "after")]
    [string]$Phase,

    [Parameter(Mandatory = $true)]
    [string]$DataFile,

    [int]$WarmupCount = 5,
    [int]$MeasurementCount = 30,
    [int]$RequestTimeoutSeconds = 180,
    [string]$OutputName = "reconnect-measurements.json",
    [string]$BaseUrl = "http://localhost:8080"
)

$ErrorActionPreference = "Stop"
$repositoryRoot = Resolve-Path (Join-Path $PSScriptRoot "..\..\..")
$resultDirectory = Join-Path $repositoryRoot "back\.agents\reports\issue-124-simulation-candle-keyset\$Phase\single-user"
New-Item -ItemType Directory -Force -Path $resultDirectory | Out-Null
$outputPath = Join-Path $resultDirectory $OutputName
$fixtures = Get-Content -Raw -Encoding UTF8 $DataFile | ConvertFrom-Json

function Invoke-CandleRequest {
    param([Parameter(Mandatory = $true)][object]$Fixture)

    $stopwatch = [System.Diagnostics.Stopwatch]::StartNew()
    $response = Invoke-WebRequest `
        -UseBasicParsing `
        -Method Get `
        -Uri "$BaseUrl/api/simulations/$($Fixture.simulationId)/candles" `
        -Headers @{ Authorization = "Bearer $($Fixture.token)" } `
        -TimeoutSec $RequestTimeoutSeconds
    $stopwatch.Stop()

    return [pscustomobject]@{
        elapsedMs = $stopwatch.Elapsed.TotalMilliseconds
        responseBytes = [System.Text.Encoding]::UTF8.GetByteCount($response.Content)
        content = $response.Content
    }
}

function Get-Percentile {
    param(
        [Parameter(Mandatory = $true)][double[]]$Values,
        [Parameter(Mandatory = $true)][double]$Percentile
    )

    $sorted = @($Values | Sort-Object)
    $index = [Math]::Max(0, [Math]::Ceiling($Percentile * $sorted.Count) - 1)
    return $sorted[$index]
}

$utf8WithoutBom = New-Object System.Text.UTF8Encoding($false)
$results = [System.Collections.Generic.List[object]]::new()
foreach ($fixture in $fixtures) {
    $scenarioStopwatch = [System.Diagnostics.Stopwatch]::StartNew()
    try {
        for ($index = 0; $index -lt $WarmupCount; $index++) {
            Invoke-CandleRequest -Fixture $fixture | Out-Null
        }

        $measurements = [System.Collections.Generic.List[object]]::new()
        $lastContent = $null
        for ($index = 0; $index -lt $MeasurementCount; $index++) {
            $measurement = Invoke-CandleRequest -Fixture $fixture
            $lastContent = $measurement.content
            $measurements.Add([pscustomobject]@{
                elapsedMs = $measurement.elapsedMs
                responseBytes = $measurement.responseBytes
            })
        }

        $body = $lastContent | ConvertFrom-Json
        $oneMinuteCount = @($body.data.candlesByTimeframe.'1m').Count
        $totalCandleCount = 0
        foreach ($property in $body.data.candlesByTimeframe.PSObject.Properties) {
            $totalCandleCount += @($property.Value).Count
        }
        $elapsedValues = [double[]]@($measurements | ForEach-Object { $_.elapsedMs })
        $responseSizes = [double[]]@($measurements | ForEach-Object { $_.responseBytes })

        $results.Add([pscustomobject]@{
            durationDays = $fixture.durationDays
            status = "completed"
            warmupCount = $WarmupCount
            measurementCount = $MeasurementCount
            p50Ms = [Math]::Round((Get-Percentile -Values $elapsedValues -Percentile 0.50), 3)
            p95Ms = [Math]::Round((Get-Percentile -Values $elapsedValues -Percentile 0.95), 3)
            averageResponseBytes = [Math]::Round(($responseSizes | Measure-Object -Average).Average, 0)
            oneMinuteCandleCount = $oneMinuteCount
            totalCandleCount = $totalCandleCount
        })
    } catch {
        $results.Add([pscustomobject]@{
            durationDays = $fixture.durationDays
            status = "failed"
            warmupCount = $WarmupCount
            measurementCount = $MeasurementCount
            elapsedBeforeFailureMs = [Math]::Round($scenarioStopwatch.Elapsed.TotalMilliseconds, 3)
            error = $_.Exception.Message
        })
    } finally {
        $scenarioStopwatch.Stop()
    }

    [System.IO.File]::WriteAllText(
        $outputPath,
        ($results | ConvertTo-Json -Depth 5),
        $utf8WithoutBom
    )
    Write-Output "Finished $($fixture.durationDays)-day reconnect scenario."
}

Write-Output "Saved single-user measurements to $outputPath"
