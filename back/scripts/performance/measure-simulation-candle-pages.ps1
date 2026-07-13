param(
    [Parameter(Mandatory = $true)]
    [string]$DataFile,

    [int]$WarmupCount = 5,
    [int]$MeasurementCount = 30,
    [int]$PageSize = 500,
    [string]$BaseUrl = "http://localhost:8080"
)

$ErrorActionPreference = "Stop"
$repositoryRoot = Resolve-Path (Join-Path $PSScriptRoot "..\..\..")
$resultDirectory = Join-Path $repositoryRoot "back\.agents\reports\issue-124-simulation-candle-keyset\after\cursor-pages"
New-Item -ItemType Directory -Force -Path $resultDirectory | Out-Null
$outputPath = Join-Path $resultDirectory "cursor-page-measurements.json"
$fixtures = Get-Content -Raw -Encoding UTF8 $DataFile | ConvertFrom-Json
$fixture = $fixtures | Sort-Object durationDays -Descending | Select-Object -First 1
$currentTime = [datetime]$fixture.currentTime
$depths = @(
    [pscustomobject]@{ name = "recent"; days = 0 },
    [pscustomobject]@{ name = "100-days"; days = 100 },
    [pscustomobject]@{ name = "200-days"; days = 200 },
    [pscustomobject]@{ name = "300-days"; days = 300 }
)

function Get-RequestUri {
    param([Parameter(Mandatory = $true)][object]$Depth)

    $base = "$BaseUrl/api/simulations/$($fixture.simulationId)/candles?limit=$PageSize"
    if ($Depth.days -eq 0) {
        return $base
    }

    $cursor = $currentTime.AddDays(-$Depth.days).ToString("yyyy-MM-ddTHH:mm:ss")
    return "$base&before=$([uri]::EscapeDataString($cursor))"
}

function Invoke-CandleRequest {
    param([Parameter(Mandatory = $true)][string]$Uri)

    $stopwatch = [System.Diagnostics.Stopwatch]::StartNew()
    $response = Invoke-WebRequest `
        -UseBasicParsing `
        -Method Get `
        -Uri $Uri `
        -Headers @{ Authorization = "Bearer $($fixture.token)" }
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

$results = foreach ($depth in $depths) {
    $uri = Get-RequestUri -Depth $depth
    for ($index = 0; $index -lt $WarmupCount; $index++) {
        Invoke-CandleRequest -Uri $uri | Out-Null
    }

    $measurements = [System.Collections.Generic.List[object]]::new()
    for ($index = 0; $index -lt $MeasurementCount; $index++) {
        $measurements.Add((Invoke-CandleRequest -Uri $uri))
    }

    $body = $measurements[$measurements.Count - 1].content | ConvertFrom-Json
    $elapsedValues = [double[]]@($measurements | ForEach-Object { $_.elapsedMs })
    $responseSizes = [double[]]@($measurements | ForEach-Object { $_.responseBytes })

    [pscustomobject]@{
        cursor = $depth.name
        pageSize = $PageSize
        warmupCount = $WarmupCount
        measurementCount = $MeasurementCount
        p50Ms = [Math]::Round((Get-Percentile -Values $elapsedValues -Percentile 0.50), 3)
        p95Ms = [Math]::Round((Get-Percentile -Values $elapsedValues -Percentile 0.95), 3)
        averageResponseBytes = [Math]::Round(($responseSizes | Measure-Object -Average).Average, 0)
        oneMinuteCandleCount = @($body.data.candlesByTimeframe.'1m').Count
        hasMore = $body.data.hasMore
    }
}

$utf8WithoutBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText(
    $outputPath,
    ($results | ConvertTo-Json -Depth 5),
    $utf8WithoutBom
)
Write-Output "Saved cursor page measurements to $outputPath"
