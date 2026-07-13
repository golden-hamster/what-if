param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("offset", "keyset")]
    [string]$Strategy,

    [Parameter(Mandatory = $true)]
    [string]$DataFile,

    [int]$PageSize = 500,
    [string]$DbContainer = "whatif-performance-mysql",
    [string]$Database = "whatif"
)

$ErrorActionPreference = "Stop"
$DbPassword = $env:PERF_DB_ROOT_PASSWORD
if ([string]::IsNullOrWhiteSpace($DbPassword)) {
    throw "PERF_DB_ROOT_PASSWORD is required."
}

$repositoryRoot = Resolve-Path (Join-Path $PSScriptRoot "..\..\..")
$resultDirectory = Join-Path $repositoryRoot "back\.agents\reports\issue-124-simulation-candle-keyset\offset-vs-keyset\explain\$Strategy"
New-Item -ItemType Directory -Force -Path $resultDirectory | Out-Null

$fixtures = Get-Content -Raw -Encoding UTF8 $DataFile | ConvertFrom-Json
$fixture = $fixtures |
    Where-Object { $_.durationDays -ge 400 } |
    Sort-Object durationDays |
    Select-Object -First 1
if ($null -eq $fixture) {
    throw "A fixture progressed for at least 400 days is required."
}

function Invoke-MySql {
    param(
        [Parameter(Mandatory = $true)][string]$Sql,
        [switch]$SkipColumnNames
    )

    $arguments = @(
        "exec",
        "--env", "MYSQL_PWD=$DbPassword",
        $DbContainer,
        "mysql",
        "--user=root",
        "--database=$Database",
        "--batch",
        "--raw"
    )
    if ($SkipColumnNames) {
        $arguments += "--skip-column-names"
    }
    $arguments += "--execute=$Sql"
    $output = & docker @arguments
    if ($LASTEXITCODE -ne 0) {
        throw "MySQL command failed."
    }
    return $output
}

function Write-Utf8WithoutBom {
    param(
        [Parameter(Mandatory = $true)][string]$Path,
        [Parameter(Mandatory = $true)][string]$Value
    )

    $utf8WithoutBom = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllText($Path, $Value, $utf8WithoutBom)
}

$simulationInfoSql = @"
SELECT a.symbol, s.start_time, s.``current_time``
FROM simulations s
JOIN assets a ON a.id = s.asset_id
WHERE s.id = $($fixture.simulationId);
"@
$simulationInfo = (Invoke-MySql -Sql $simulationInfoSql -SkipColumnNames) -split "`t"
if ($simulationInfo.Count -lt 3) {
    throw "Could not load simulation $($fixture.simulationId)."
}

$assetSymbol = $simulationInfo[0]
$startTime = [datetime]$simulationInfo[1]
$currentTime = [datetime]$simulationInfo[2]
$startTimeText = $startTime.ToString("yyyy-MM-dd HH:mm:ss")
$lowerBoundSql = @"
SELECT MIN(initial_window.open_time)
FROM (
    SELECT c.open_time
    FROM candles c
    JOIN assets a ON a.id = c.asset_id
    WHERE a.symbol = '$assetSymbol'
      AND c.timeframe = '1m'
      AND c.open_time < '$startTimeText'
      AND c.close_time < '$startTimeText'
    ORDER BY c.open_time DESC
    LIMIT 100
) initial_window;
"@
$visibleLowerBound = (Invoke-MySql -Sql $lowerBoundSql -SkipColumnNames | Select-Object -First 1).Trim()
if ([string]::IsNullOrWhiteSpace($visibleLowerBound)) {
    throw "Could not resolve the visible candle lower bound."
}

$depths = @(
    [pscustomobject]@{ name = "recent"; days = 0 },
    [pscustomobject]@{ name = "100-days-ago"; days = 100 },
    [pscustomobject]@{ name = "200-days-ago"; days = 200 },
    [pscustomobject]@{ name = "300-days-ago"; days = 300 }
)

foreach ($depth in $depths) {
    $cursor = $currentTime.AddDays(-$depth.days)
    $cursorText = $cursor.ToString("yyyy-MM-dd HH:mm:ss")
    if ($Strategy -eq "offset") {
        $offset = [long]$depth.days * 24L * 60L
        $sql = @"
EXPLAIN ANALYZE
SELECT c.*
FROM candles c
JOIN assets a ON a.id = c.asset_id
WHERE a.symbol = '$assetSymbol'
  AND c.timeframe = '1m'
  AND c.open_time >= '$visibleLowerBound'
  AND c.open_time < '$($currentTime.ToString("yyyy-MM-dd HH:mm:ss"))'
  AND c.close_time < '$($currentTime.ToString("yyyy-MM-dd HH:mm:ss"))'
ORDER BY c.open_time DESC
LIMIT $PageSize OFFSET $offset;
"@
    } else {
        $sql = @"
EXPLAIN ANALYZE
SELECT c.*
FROM candles c
JOIN assets a ON a.id = c.asset_id
WHERE a.symbol = '$assetSymbol'
  AND c.timeframe = '1m'
  AND c.open_time >= '$visibleLowerBound'
  AND c.open_time < '$cursorText'
  AND c.close_time < '$cursorText'
ORDER BY c.open_time DESC
LIMIT $PageSize;
"@
    }

    $sqlPath = Join-Path $resultDirectory "$($depth.name).sql"
    $explainPath = Join-Path $resultDirectory "$($depth.name).txt"
    Write-Utf8WithoutBom -Path $sqlPath -Value $sql.Trim()
    $explain = Invoke-MySql -Sql $sql -SkipColumnNames
    Write-Utf8WithoutBom -Path $explainPath -Value (($explain -join [Environment]::NewLine).Trim())
}

Write-Output "Saved $Strategy EXPLAIN ANALYZE output to $resultDirectory"
