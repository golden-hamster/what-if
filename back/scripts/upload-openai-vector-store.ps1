[CmdletBinding()]
param(
    [string]$ManifestPath = "",
    [string]$OpenAiBaseUrl = "https://api.openai.com",
    [string]$VectorStoreId = $env:OPENAI_VECTOR_STORE_ID,
    [string]$VectorStoreName = "whatif-rag",
    [switch]$DryRun,
    [switch]$ReplaceExisting
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Net.Http

if ([string]::IsNullOrWhiteSpace($ManifestPath)) {
    $ManifestPath = Join-Path $PSScriptRoot "..\..\rag\manifest.json"
}

function Get-OptionalProperty {
    param([object]$InputObject, [string]$Name)

    $property = $InputObject.PSObject.Properties[$Name]
    if ($null -eq $property) {
        return $null
    }
    return $property.Value
}

function ConvertTo-UnixTimestamp {
    param([string]$Date)

    $parsed = [DateTime]::ParseExact(
        $Date,
        "yyyy-MM-dd",
        [Globalization.CultureInfo]::InvariantCulture
    )
    $utc = [DateTime]::SpecifyKind($parsed, [DateTimeKind]::Utc)
    return [DateTimeOffset]::new($utc).ToUnixTimeSeconds()
}

function Get-FirstUrl {
    param([string]$Content)

    $match = [regex]::Match($Content, "https?://[^\s\]\)]+")
    if ($match.Success) {
        return $match.Value.TrimEnd([char[]]".,")
    }
    return $null
}

function Get-StableEventFilename {
    param([string]$Date, [string]$Title)

    $sha = [Security.Cryptography.SHA256]::Create()
    try {
        $bytes = [Text.Encoding]::UTF8.GetBytes($Title)
        $hash = ([BitConverter]::ToString($sha.ComputeHash($bytes))).Replace("-", "").ToLowerInvariant()
        return "$Date-$($hash.Substring(0, 12)).md"
    } finally {
        $sha.Dispose()
    }
}

function Get-DocumentType {
    param([object]$Document)

    $documentType = [string](Get-OptionalProperty $Document "document_type")
    if (-not [string]::IsNullOrWhiteSpace($documentType)) {
        return $documentType
    }

    $sourceType = [string](Get-OptionalProperty $Document "source_type")
    $categories = @((Get-OptionalProperty $Document "category"))
    if ($sourceType -eq "original-government-pdf") {
        return "original"
    }
    if ($sourceType -eq "project-source-code") {
        return "internal"
    }
    if ($categories -contains "trading-strategy" -or $categories -contains "trading-analysis-framework") {
        return "strategy"
    }
    return "guidance"
}

function Get-ManifestSourceUrl {
    param([object]$Document, [string]$Content)

    $sourceUrl = Get-OptionalProperty $Document "source_url"
    if (-not [string]::IsNullOrWhiteSpace([string]$sourceUrl)) {
        return [string]$sourceUrl
    }
    $sourceUrls = @((Get-OptionalProperty $Document "source_urls"))
    if ($sourceUrls.Count -gt 0 -and -not [string]::IsNullOrWhiteSpace([string]$sourceUrls[0])) {
        return [string]$sourceUrls[0]
    }
    return Get-FirstUrl $Content
}

function Get-Publisher {
    param([object]$Document)

    $publisher = Get-OptionalProperty $Document "publisher"
    if (-not [string]::IsNullOrWhiteSpace([string]$publisher)) {
        return [string]$publisher
    }
    return "WhatIf"
}

function New-StaticUploadUnit {
    param([object]$Document, [string]$FilePath)

    $content = ""
    if ([IO.Path]::GetExtension($FilePath) -eq ".md") {
        $content = [IO.File]::ReadAllText($FilePath, [Text.Encoding]::UTF8)
    }
    $categories = @((Get-OptionalProperty $Document "category"))
    $attributes = [ordered]@{
        document_type = Get-DocumentType $Document
        topic = ($categories -join ",")
        title = [string]$Document.title
        publisher = Get-Publisher $Document
        language = [string]$Document.language
        source_type = [string]$Document.source_type
    }
    $sourceUrl = Get-ManifestSourceUrl $Document $content
    if (-not [string]::IsNullOrWhiteSpace($sourceUrl)) {
        $attributes.source_url = $sourceUrl
    }
    $publishedAt = Get-OptionalProperty $Document "published_at"
    if (-not [string]::IsNullOrWhiteSpace([string]$publishedAt)) {
        $attributes.published_at = ConvertTo-UnixTimestamp ([string]$publishedAt)
    }

    return [pscustomobject]@{
        FilePath = $FilePath
        Temporary = $false
        Attributes = $attributes
    }
}

function New-EventUploadUnits {
    param([object]$Document, [string]$FilePath, [string]$TemporaryDirectory)

    $content = [IO.File]::ReadAllText($FilePath, [Text.Encoding]::UTF8)
    $pattern = "(?ms)^## (?<date>\d{4}-\d{2}-\d{2}) - (?<title>[^\r\n]+)\r?\n(?<body>.*?)(?=^## \d{4}-\d{2}-\d{2} - |\z)"
    $matches = [regex]::Matches($content, $pattern)
    if ($matches.Count -eq 0) {
        throw "이벤트 블록을 찾을 수 없습니다: $FilePath"
    }

    $units = [Collections.Generic.List[object]]::new()
    foreach ($match in $matches) {
        $date = $match.Groups["date"].Value
        $title = $match.Groups["title"].Value.Trim()
        $body = $match.Groups["body"].Value.Trim()
        $categoryMatch = [regex]::Match($body, "(?m)^- category: (?<category>[^\r\n]+)$")
        $sourceMatch = [regex]::Match($body, "(?m)^  - (?<url>https?://\S+)\s*$")
        if (-not $sourceMatch.Success) {
            throw "이벤트 출처를 찾을 수 없습니다: $FilePath / $date / $title"
        }

        $eventFilename = Get-StableEventFilename $date $title
        $eventPath = Join-Path $TemporaryDirectory $eventFilename
        $eventContent = "# $title`r`n`r`n$body`r`n"
        [IO.File]::WriteAllText($eventPath, $eventContent, [Text.UTF8Encoding]::new($false))
        $category = if ($categoryMatch.Success) { $categoryMatch.Groups["category"].Value.Trim() } else { "historical-event" }
        $units.Add([pscustomobject]@{
            FilePath = $eventPath
            Temporary = $true
            Attributes = [ordered]@{
                document_type = "event"
                topic = $category
                symbol = "BTC"
                published_at = ConvertTo-UnixTimestamp $date
                title = $title
                publisher = "99Bitcoins"
                source_url = $sourceMatch.Groups["url"].Value.Trim()
                language = [string]$Document.language
                source_type = [string]$Document.source_type
            }
        })
    }
    return $units
}

function Assert-UploadUnit {
    param([object]$Unit)

    if (-not (Test-Path -LiteralPath $Unit.FilePath -PathType Leaf)) {
        throw "업로드 파일이 없습니다: $($Unit.FilePath)"
    }
    foreach ($required in @("document_type", "title", "language", "source_type")) {
        if ([string]::IsNullOrWhiteSpace([string]$Unit.Attributes[$required])) {
            throw "필수 attribute가 없습니다: $required / $($Unit.FilePath)"
        }
    }
    if ($Unit.Attributes.Count -gt 16) {
        throw "OpenAI attribute 제한(16개)을 초과했습니다: $($Unit.FilePath)"
    }
    foreach ($entry in $Unit.Attributes.GetEnumerator()) {
        if ($entry.Value -is [string] -and $entry.Value.Length -gt 256) {
            throw "OpenAI attribute 값이 256자를 초과했습니다: $($entry.Key) / $($Unit.FilePath)"
        }
    }
}

function Invoke-OpenAiJson {
    param(
        [System.Net.Http.HttpClient]$Client,
        [System.Net.Http.HttpMethod]$Method,
        [string]$Path,
        [object]$Body = $null
    )

    $request = [Net.Http.HttpRequestMessage]::new($Method, $Path)
    try {
        if ($null -ne $Body) {
            $json = $Body | ConvertTo-Json -Depth 12 -Compress
            $request.Content = [Net.Http.StringContent]::new($json, [Text.Encoding]::UTF8, "application/json")
        }
        $response = $Client.SendAsync($request).GetAwaiter().GetResult()
        $responseBody = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
        if (-not $response.IsSuccessStatusCode) {
            throw "OpenAI API 요청 실패: $([int]$response.StatusCode) $($response.ReasonPhrase) / $responseBody"
        }
        if ([string]::IsNullOrWhiteSpace($responseBody)) {
            return $null
        }
        return $responseBody | ConvertFrom-Json
    } finally {
        $request.Dispose()
    }
}

function Send-OpenAiFile {
    param([System.Net.Http.HttpClient]$Client, [string]$FilePath)

    $multipart = [Net.Http.MultipartFormDataContent]::new()
    $stream = $null
    try {
        $multipart.Add([Net.Http.StringContent]::new("assistants"), "purpose")
        $stream = [IO.File]::OpenRead($FilePath)
        $fileContent = [Net.Http.StreamContent]::new($stream)
        $fileContent.Headers.ContentType = [Net.Http.Headers.MediaTypeHeaderValue]::new("application/octet-stream")
        $multipart.Add($fileContent, "file", [IO.Path]::GetFileName($FilePath))
        $response = $Client.PostAsync("/v1/files", $multipart).GetAwaiter().GetResult()
        $responseBody = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
        if (-not $response.IsSuccessStatusCode) {
            throw "OpenAI 파일 업로드 실패: $([int]$response.StatusCode) $($response.ReasonPhrase) / $responseBody"
        }
        return $responseBody | ConvertFrom-Json
    } finally {
        $multipart.Dispose()
        if ($null -ne $stream) {
            $stream.Dispose()
        }
    }
}

function Get-VectorStoreFiles {
    param([System.Net.Http.HttpClient]$Client, [string]$StoreId)

    $files = [Collections.Generic.List[object]]::new()
    $after = $null
    do {
        $path = "/v1/vector_stores/$StoreId/files?limit=100"
        if (-not [string]::IsNullOrWhiteSpace($after)) {
            $path += "&after=$([Uri]::EscapeDataString($after))"
        }
        $page = Invoke-OpenAiJson $Client ([Net.Http.HttpMethod]::Get) $path
        foreach ($file in @($page.data)) {
            $files.Add($file)
        }
        $hasMore = [bool]$page.has_more
        $after = if ($files.Count -gt 0) { [string]$files[$files.Count - 1].id } else { $null }
    } while ($hasMore)
    return $files
}

$resolvedManifestPath = [IO.Path]::GetFullPath($ManifestPath)
if (-not (Test-Path -LiteralPath $resolvedManifestPath -PathType Leaf)) {
    throw "manifest를 찾을 수 없습니다: $resolvedManifestPath"
}

$manifest = Get-Content -Raw -Encoding UTF8 -LiteralPath $resolvedManifestPath | ConvertFrom-Json
$manifestDirectory = Split-Path -Parent $resolvedManifestPath
$temporaryDirectory = Join-Path ([IO.Path]::GetTempPath()) ("whatif-rag-" + [Guid]::NewGuid().ToString("N"))
[IO.Directory]::CreateDirectory($temporaryDirectory) | Out-Null

try {
    $units = [Collections.Generic.List[object]]::new()
    foreach ($document in @($manifest.documents)) {
        $filePath = [IO.Path]::GetFullPath((Join-Path $manifestDirectory ([string]$document.path)))
        if (-not (Test-Path -LiteralPath $filePath -PathType Leaf)) {
            throw "manifest가 가리키는 파일이 없습니다: $filePath"
        }
        if ([string]$document.source_type -eq "authored-event-summary") {
            foreach ($unit in @(New-EventUploadUnits $document $filePath $temporaryDirectory)) {
                $units.Add($unit)
            }
        } else {
            $units.Add((New-StaticUploadUnit $document $filePath))
        }
    }

    foreach ($unit in $units) {
        Assert-UploadUnit $unit
    }
    $eventCount = @($units | Where-Object { $_.Attributes.document_type -eq "event" }).Count
    $staticCount = $units.Count - $eventCount
    Write-Host "RAG upload validation completed: total=$($units.Count), static=$staticCount, events=$eventCount"

    if ($DryRun) {
        Write-Host "DryRun completed. No OpenAI API request was sent."
        return
    }
    if ([string]::IsNullOrWhiteSpace($env:OPENAI_API_KEY)) {
        throw "OPENAI_API_KEY 환경 변수가 필요합니다."
    }

    $client = [Net.Http.HttpClient]::new()
    try {
        $client.BaseAddress = [Uri]::new($OpenAiBaseUrl.TrimEnd("/"))
        $client.DefaultRequestHeaders.Authorization = [Net.Http.Headers.AuthenticationHeaderValue]::new(
            "Bearer",
            $env:OPENAI_API_KEY
        )
        $client.Timeout = [TimeSpan]::FromMinutes(10)

        if ([string]::IsNullOrWhiteSpace($VectorStoreId)) {
            $store = Invoke-OpenAiJson $client ([Net.Http.HttpMethod]::Post) "/v1/vector_stores" @{
                name = $VectorStoreName
            }
            $VectorStoreId = [string]$store.id
            Write-Host "Created vector store: $VectorStoreId"
        } else {
            $existingFiles = @(Get-VectorStoreFiles $client $VectorStoreId)
            if ($existingFiles.Count -gt 0 -and -not $ReplaceExisting) {
                throw "Vector store $VectorStoreId 에 파일이 이미 있습니다. 새 store를 사용하거나 -ReplaceExisting을 지정하세요."
            }
            if ($ReplaceExisting) {
                foreach ($existingFile in $existingFiles) {
                    Invoke-OpenAiJson $client ([Net.Http.HttpMethod]::Delete) "/v1/vector_stores/$VectorStoreId/files/$($existingFile.id)" | Out-Null
                }
                Write-Host "Detached existing vector store files: count=$($existingFiles.Count)"
            }
        }

        $attachedFiles = [Collections.Generic.List[object]]::new()
        $index = 0
        foreach ($unit in $units) {
            $index++
            $uploadedFile = Send-OpenAiFile $client $unit.FilePath
            $attachedFile = Invoke-OpenAiJson $client ([Net.Http.HttpMethod]::Post) "/v1/vector_stores/$VectorStoreId/files" @{
                file_id = [string]$uploadedFile.id
                attributes = $unit.Attributes
            }
            $attachedFiles.Add($attachedFile)
            Write-Host "Attached $index/$($units.Count): $([IO.Path]::GetFileName($unit.FilePath))"
        }

        foreach ($attachedFile in $attachedFiles) {
            do {
                $status = Invoke-OpenAiJson $client ([Net.Http.HttpMethod]::Get) "/v1/vector_stores/$VectorStoreId/files/$($attachedFile.id)"
                if ($status.status -eq "failed") {
                    throw "Vector store file indexing failed: $($attachedFile.id) / $($status.last_error | ConvertTo-Json -Compress)"
                }
                if ($status.status -ne "completed") {
                    Start-Sleep -Seconds 2
                }
            } while ($status.status -ne "completed")
        }

        Write-Host "OpenAI vector store is ready: $VectorStoreId"
        Write-Host "Set OPENAI_VECTOR_STORE_IDS=$VectorStoreId for the application."
    } finally {
        $client.Dispose()
    }
} finally {
    if (Test-Path -LiteralPath $temporaryDirectory) {
        Remove-Item -LiteralPath $temporaryDirectory -Recurse -Force
    }
}
