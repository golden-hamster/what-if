param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("before", "after")]
    [string]$Phase,

    [Parameter(Mandatory = $true)]
    [ValidateSet("linear-ramp", "constant")]
    [string]$Mode,

    [Parameter(Mandatory = $true)]
    [string]$DataFile,

    [int]$Rate = 1,
    [int]$RunNumber = 1,
    [string]$Duration = "60s",
    [int]$RampStartRate = 1,
    [int]$RampTargetRate = 20,
    [string]$RampDuration = "3m",
    [int]$PreAllocatedVUs = 20,
    [int]$MaxVUs = 50,
    [switch]$SkipDashboard,
    [string]$BaseUrl = "http://localhost:8080",
    [string]$AppContainer = "whatif-performance-app",
    [string]$DbContainer = "whatif-performance-mysql"
)

$ErrorActionPreference = "Stop"
$DbPassword = $env:PERF_DB_ROOT_PASSWORD
if ([string]::IsNullOrWhiteSpace($DbPassword)) {
    throw "PERF_DB_ROOT_PASSWORD is required."
}

$repositoryRoot = Resolve-Path (Join-Path $PSScriptRoot "..\..\..")
$resultDirectory = Join-Path $repositoryRoot "back\.agents\reports\issue-124-simulation-candle-keyset\$Phase\ramp"
New-Item -ItemType Directory -Force -Path $resultDirectory | Out-Null

$resultName = if ($Mode -eq "linear-ramp") { "linear-ramp-run-$RunNumber" } else { "rps-$Rate-run-$RunNumber" }
$htmlPath = Join-Path $resultDirectory "$resultName.html"
$summaryPath = Join-Path $resultDirectory "$resultName-summary.json"
$rawPath = Join-Path $resultDirectory "$resultName-raw.json.gz"
$dbStatsPath = Join-Path $resultDirectory "$resultName-db-statements.csv"
$containerStatsPath = Join-Path $resultDirectory "$resultName-container-stats.ndjson"
$scriptPath = Join-Path $PSScriptRoot "simulation-candle-reconnect.js"
$k6Path = "C:\Program Files\k6\k6.exe"
if (-not (Test-Path $k6Path)) {
    $k6Path = (Get-Command k6 -ErrorAction Stop).Source
}

& docker exec --env "MYSQL_PWD=$DbPassword" $DbContainer `
    mysql --user=root --database=performance_schema `
    --execute="TRUNCATE TABLE events_statements_summary_by_digest;"
if ($LASTEXITCODE -ne 0) {
    throw "Failed to reset MySQL statement metrics."
}

$dockerPath = (Get-Command docker -ErrorAction Stop).Source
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

$env:BASE_URL = $BaseUrl
$env:DATA_FILE = (Resolve-Path $DataFile).Path
$env:TEST_MODE = $Mode
$env:RATE = $Rate
$env:DURATION = $Duration
$env:RAMP_START_RATE = $RampStartRate
$env:RAMP_TARGET_RATE = $RampTargetRate
$env:RAMP_DURATION = $RampDuration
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

try {
    & $k6Path run --out "json=$rawPath" $scriptPath
    $k6ExitCode = $LASTEXITCODE
} finally {
    Stop-Job $statsJob -ErrorAction SilentlyContinue
    Receive-Job $statsJob -ErrorAction SilentlyContinue | Set-Content -Encoding UTF8 $containerStatsPath
    Remove-Job $statsJob -Force -ErrorAction SilentlyContinue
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

if ($k6ExitCode -ne 0) {
    throw "k6 exited with code $k6ExitCode."
}

Write-Output "Saved performance artifacts to $resultDirectory"
