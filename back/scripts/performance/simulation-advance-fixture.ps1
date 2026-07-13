param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("no-state", "with-state")]
    [string]$Scenario,

    [Parameter(Mandatory = $true)]
    [ValidateRange(1, 1000)]
    [int]$UserCount,

    [Parameter(Mandatory = $true)]
    [string]$OutputPath,

    [string]$BaseUrl = "http://localhost:8080",
    [string]$DbContainer = "whatif-performance-mysql",
    [string]$Database = "whatif",
    [datetime]$StartTime = "2021-01-01T00:01:00"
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

$prefix = "perf120-$Scenario"
$startTimeText = $StartTime.ToString("yyyy-MM-dd HH:mm:ss")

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
for ($index = 1; $index -le $UserCount; $index++) {
    $username = "{0}-{1:D4}" -f $prefix, $index
    $signupResponse = Invoke-PostJson `
        -Uri "$BaseUrl/api/auth/signup" `
        -Body @{
            username = $username
            password = $UserPassword
            nickname = "perf-$index"
        }
    $token = $signupResponse.data.accessToken
    $authHeaders = @{
        Authorization = "Bearer $token"
        "Idempotency-Key" = [guid]::NewGuid().ToString()
    }
    $simulationResponse = Invoke-PostJson `
        -Uri "$BaseUrl/api/simulations" `
        -Body @{} `
        -Headers $authHeaders

    $fixtures.Add([pscustomobject]@{
        token = $token
        simulationId = $simulationResponse.data.simulationId
    })
}

$timeUpdateSql = @'
UPDATE simulations s
JOIN users u ON u.id = s.user_id
SET s.start_time = '{START_TIME}', s.`current_time` = '{START_TIME}'
WHERE u.username LIKE '{PREFIX}-%';
'@.Replace("{START_TIME}", $startTimeText).Replace("{PREFIX}", $prefix)
Invoke-MySql -Sql $timeUpdateSql

if ($Scenario -eq "with-state") {
    foreach ($fixture in $fixtures) {
        $headers = @{
            Authorization = "Bearer $($fixture.token)"
            "Idempotency-Key" = [guid]::NewGuid().ToString()
        }
        Invoke-PostJson `
            -Uri "$BaseUrl/api/simulations/$($fixture.simulationId)/orders/market" `
            -Body @{ side = "BUY"; margin = 1000; leverage = 1 } `
            -Headers $headers | Out-Null

        $headers["Idempotency-Key"] = [guid]::NewGuid().ToString()
        Invoke-PostJson `
            -Uri "$BaseUrl/api/simulations/$($fixture.simulationId)/orders/limit" `
            -Body @{ side = "BUY"; margin = 100; leverage = 1; limitPrice = 1 } `
            -Headers $headers | Out-Null
    }
}

$outputDirectory = Split-Path -Parent $OutputPath
New-Item -ItemType Directory -Force -Path $outputDirectory | Out-Null
$json = $fixtures | ConvertTo-Json -Depth 5
$utf8WithoutBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText([System.IO.Path]::GetFullPath($OutputPath), $json, $utf8WithoutBom)
Write-Output "Created $UserCount fixtures at $OutputPath"
