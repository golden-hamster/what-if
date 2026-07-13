param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("duration", "ramp")]
    [string]$Scenario,

    [Parameter(Mandatory = $true)]
    [string]$OutputPath,

    [int]$UserCount = 50,
    [int]$RampDurationDays = 100,
    [string]$BaseUrl = "http://localhost:8080",
    [string]$DbContainer = "whatif-performance-mysql",
    [string]$Database = "whatif",
    [datetime]$StartTime = "2024-01-01T00:00:00"
)

$ErrorActionPreference = "Stop"
$DbPassword = $env:PERF_DB_ROOT_PASSWORD
$UserPassword = $env:PERF_USER_PASSWORD
$ExpectedVolume = if ([string]::IsNullOrWhiteSpace($env:PERF_MYSQL_VOLUME)) {
    "whatif_performance_mysql_data"
} else {
    $env:PERF_MYSQL_VOLUME
}

if ([string]::IsNullOrWhiteSpace($DbPassword)) {
    throw "PERF_DB_ROOT_PASSWORD is required."
}
if ([string]::IsNullOrWhiteSpace($UserPassword)) {
    throw "PERF_USER_PASSWORD is required."
}

$containerInfo = & docker inspect $DbContainer | ConvertFrom-Json
if ($LASTEXITCODE -ne 0 -or $null -eq $containerInfo) {
    throw "Could not inspect performance MySQL container '$DbContainer'."
}
$mountedVolume = $containerInfo.Mounts |
    Where-Object { $_.Destination -eq "/var/lib/mysql" } |
    Select-Object -ExpandProperty Name -First 1
if ($mountedVolume -ne $ExpectedVolume) {
    throw "Performance MySQL must use the dedicated volume '$ExpectedVolume'."
}

$prefix = "perf124-$Scenario"
$startTimeText = $StartTime.ToString("yyyy-MM-dd HH:mm:ss")
$durations = if ($Scenario -eq "duration") { @(1, 30, 100, 200, 300) } else { @($RampDurationDays) }
$targetUserCount = if ($Scenario -eq "duration") { $durations.Count } else { $UserCount }

function Invoke-MySql {
    param([Parameter(Mandatory = $true)][string]$Sql)

    & docker exec --env "MYSQL_PWD=$DbPassword" $DbContainer `
        mysql --user=root --database=$Database --batch --raw "--execute=$Sql"
    if ($LASTEXITCODE -ne 0) {
        throw "MySQL command failed."
    }
}

function Invoke-PostJson {
    param(
        [Parameter(Mandatory = $true)][string]$Uri,
        [Parameter(Mandatory = $true)][object]$Body,
        [hashtable]$Headers = @{}
    )

    return Invoke-RestMethod `
        -Method Post `
        -Uri $Uri `
        -Headers $Headers `
        -ContentType "application/json" `
        -Body ($Body | ConvertTo-Json -Depth 5)
}

$cleanupSql = @'
TRUNCATE TABLE idempotency_keys;
DELETE FROM outbox_events WHERE aggregate_type = 'SIMULATION' AND aggregate_id IN (
    SELECT s.id FROM simulations s JOIN users u ON u.id = s.user_id WHERE u.username LIKE '{PREFIX}-%'
);
DELETE FROM ai_summaries WHERE simulation_id IN (
    SELECT s.id FROM simulations s JOIN users u ON u.id = s.user_id WHERE u.username LIKE '{PREFIX}-%'
);
DELETE FROM simulation_stats WHERE simulation_id IN (
    SELECT s.id FROM simulations s JOIN users u ON u.id = s.user_id WHERE u.username LIKE '{PREFIX}-%'
);
DELETE FROM positions WHERE user_id IN (SELECT id FROM users WHERE username LIKE '{PREFIX}-%');
DELETE FROM orders WHERE user_id IN (SELECT id FROM users WHERE username LIKE '{PREFIX}-%');
DELETE FROM simulations WHERE user_id IN (SELECT id FROM users WHERE username LIKE '{PREFIX}-%');
DELETE FROM accounts WHERE user_id IN (SELECT id FROM users WHERE username LIKE '{PREFIX}-%');
DELETE FROM users WHERE username LIKE '{PREFIX}-%';
'@.Replace("{PREFIX}", $prefix)
Invoke-MySql -Sql $cleanupSql

$fixtures = [System.Collections.Generic.List[object]]::new()
for ($index = 1; $index -le $targetUserCount; $index++) {
    $durationDays = if ($Scenario -eq "duration") { $durations[$index - 1] } else { $RampDurationDays }
    $username = "{0}-{1:D4}" -f $prefix, $index
    $signupResponse = Invoke-PostJson `
        -Uri "$BaseUrl/api/auth/signup" `
        -Body @{
            username = $username
            password = $UserPassword
            nickname = "perf-$index"
        }
    $token = $signupResponse.data.accessToken
    $simulationResponse = Invoke-PostJson `
        -Uri "$BaseUrl/api/simulations" `
        -Body @{} `
        -Headers @{
            Authorization = "Bearer $token"
            "Idempotency-Key" = [guid]::NewGuid().ToString()
        }
    $simulationId = $simulationResponse.data.simulationId
    $currentTime = $StartTime.AddDays($durationDays)
    $currentTimeText = $currentTime.ToString("yyyy-MM-dd HH:mm:ss")
    Invoke-MySql -Sql @"
UPDATE simulations
SET start_time = '$startTimeText', ``current_time`` = '$currentTimeText'
WHERE id = $simulationId;
"@

    $fixtures.Add([pscustomobject]@{
        token = $token
        simulationId = $simulationId
        durationDays = $durationDays
        startTime = $StartTime.ToString("o")
        currentTime = $currentTime.ToString("o")
        cursor100DaysAgo = $currentTime.AddDays(-100).ToString("o")
        cursor300DaysAgo = $currentTime.AddDays(-300).ToString("o")
    })
}

$outputDirectory = Split-Path -Parent $OutputPath
New-Item -ItemType Directory -Force -Path $outputDirectory | Out-Null
$utf8WithoutBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText(
    [System.IO.Path]::GetFullPath($OutputPath),
    ($fixtures | ConvertTo-Json -Depth 5),
    $utf8WithoutBom
)
Write-Output "Created $targetUserCount fixtures at $OutputPath"
