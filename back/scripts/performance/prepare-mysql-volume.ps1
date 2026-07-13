param(
    [string]$SourceVolume = "mysql8_data",
    [string]$TargetVolume = "whatif_performance_mysql_data",
    [switch]$Force
)

$ErrorActionPreference = "Stop"

function Get-RunningContainersUsingVolume {
    param([Parameter(Mandatory = $true)][string]$Volume)

    return @(& docker ps --filter "volume=$Volume" --format "{{.Names}}")
}

$sourceExists = & docker volume ls --quiet --filter "name=^$SourceVolume$"
if ($LASTEXITCODE -ne 0 -or $sourceExists -ne $SourceVolume) {
    throw "Source volume '$SourceVolume' does not exist."
}

$sourceContainers = Get-RunningContainersUsingVolume -Volume $SourceVolume
if ($sourceContainers.Count -gt 0) {
    throw "Stop containers using '$SourceVolume' before cloning: $($sourceContainers -join ', ')"
}

$targetExists = & docker volume ls --quiet --filter "name=^$TargetVolume$"
if ($targetExists -eq $TargetVolume) {
    $targetContainers = Get-RunningContainersUsingVolume -Volume $TargetVolume
    if ($targetContainers.Count -gt 0) {
        throw "Stop containers using '$TargetVolume' before replacing it: $($targetContainers -join ', ')"
    }
    if (-not $Force) {
        throw "Target volume '$TargetVolume' already exists. Use -Force to replace it."
    }
    & docker volume rm $TargetVolume | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to remove target volume '$TargetVolume'."
    }
}

& docker volume create $TargetVolume | Out-Null
if ($LASTEXITCODE -ne 0) {
    throw "Failed to create target volume '$TargetVolume'."
}

& docker run --rm `
    --volume "${SourceVolume}:/source:ro" `
    --volume "${TargetVolume}:/target" `
    alpine:3.20 `
    sh -c "cp -a /source/. /target/"
if ($LASTEXITCODE -ne 0) {
    throw "Failed to clone '$SourceVolume' to '$TargetVolume'."
}

Write-Output "Cloned '$SourceVolume' to dedicated performance volume '$TargetVolume'."
