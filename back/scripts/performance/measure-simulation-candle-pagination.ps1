param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("offset", "keyset")]
    [string]$Strategy,

    [Parameter(Mandatory = $true)]
    [string]$DataFile,

    [int]$WarmupCount = 5,
    [int]$MeasurementCount = 30,
    [int]$PageSize = 500,
    [string]$BaseUrl = "http://localhost:8080"
)

$ErrorActionPreference = "Stop"
$repositoryRoot = Resolve-Path (Join-Path $PSScriptRoot "..\..\..")
$resultDirectory = Join-Path $repositoryRoot "back\.agents\reports\issue-124-simulation-candle-keyset\offset-vs-keyset\single-user"
$outputPath = Join-Path $resultDirectory "$Strategy-measurements.json"
New-Item -ItemType Directory -Force -Path $resultDirectory | Out-Null

$fixtures = Get-Content -Raw -Encoding UTF8 $DataFile | ConvertFrom-Json
$fixture = $fixtures |
    Where-Object { $_.durationDays -ge 400 } |
    Sort-Object durationDays |
    Select-Object -First 1
if ($null -eq $fixture) {
    throw "A fixture progressed for at least 400 days is required."
}

$currentTime = [datetime]$fixture.currentTime
$depths = @(
    [pscustomobject]@{ name = "recent"; days = 0 },
    [pscustomobject]@{ name = "100-days-ago"; days = 100 },
    [pscustomobject]@{ name = "200-days-ago"; days = 200 },
    [pscustomobject]@{ name = "300-days-ago"; days = 300 }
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

function Get-Sha256 {
    param([Parameter(Mandatory = $true)][string]$Value)

    $sha256 = [System.Security.Cryptography.SHA256]::Create()
    try {
        $bytes = [System.Text.Encoding]::UTF8.GetBytes($Value)
        $hash = $sha256.ComputeHash($bytes)
        return ([System.BitConverter]::ToString($hash)).Replace("-", "").ToLowerInvariant()
    } finally {
        $sha256.Dispose()
    }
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
    $candles = @($body.data.candlesByTimeframe.'1m')
    if ($candles.Count -ne $PageSize) {
        throw "$($depth.name) returned $($candles.Count) one-minute candles; expected $PageSize."
    }

    $fingerprintSource = $candles |
        ForEach-Object {
            "$($_.sequence)|$($_.startSequence)|$($_.endSequence)|$($_.openPrice)|$($_.highPrice)|$($_.lowPrice)|$($_.closePrice)|$($_.volume)"
        }
    $elapsedValues = [double[]]@($measurements | ForEach-Object { $_.elapsedMs })
    $responseSizes = [double[]]@($measurements | ForEach-Object { $_.responseBytes })

    [pscustomobject]@{
        strategy = $Strategy
        depth = $depth.name
        depthDays = $depth.days
        simulationId = $fixture.simulationId
        pageSize = $PageSize
        warmupCount = $WarmupCount
        measurementCount = $MeasurementCount
        averageMs = [Math]::Round(($elapsedValues | Measure-Object -Average).Average, 3)
        p50Ms = [Math]::Round((Get-Percentile -Values $elapsedValues -Percentile 0.50), 3)
        p95Ms = [Math]::Round((Get-Percentile -Values $elapsedValues -Percentile 0.95), 3)
        p99Ms = [Math]::Round((Get-Percentile -Values $elapsedValues -Percentile 0.99), 3)
        averageResponseBytes = [Math]::Round(($responseSizes | Measure-Object -Average).Average, 0)
        oneMinuteCandleCount = $candles.Count
        firstSequence = $candles[0].sequence
        lastSequence = $candles[$candles.Count - 1].sequence
        firstStartSequence = $candles[0].startSequence
        lastEndSequence = $candles[$candles.Count - 1].endSequence
        pageFingerprint = Get-Sha256 -Value ($fingerprintSource -join "`n")
        hasMore = $body.data.hasMore
        samplesMs = @($elapsedValues | ForEach-Object { [Math]::Round($_, 3) })
    }
}

$utf8WithoutBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText(
    $outputPath,
    ($results | ConvertTo-Json -Depth 8),
    $utf8WithoutBom
)
Write-Output "Saved $Strategy pagination measurements to $outputPath"
