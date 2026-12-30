# =============================================================================
#  Melody Player release pipeline.
#
#  Usage (from the repo root):
#    powershell -ExecutionPolicy Bypass -File tools\release.ps1
#        Read version from app/build.gradle.kts, run unit tests + assembleRelease,
#        copy the APK to MelodyPlayer/dist, gzip R8 mapping.txt into
#        backup/mappings/Melody-Player-<version>-mapping.txt.gz, print SHA256.
#
#    powershell -ExecutionPolicy Bypass -File tools\release.ps1 -SkipBuild
#        Package the existing build outputs without running Gradle.
#
#    powershell -ExecutionPolicy Bypass -File tools\release.ps1 -Publish
#        Package, then create/reuse the GitHub Release for v<version>, upload the
#        APK and the mapping archive. Release notes are read from
#        tools/release-notes/<version>.md (or -NotesFile). Token comes from
#        `git credential fill` and is never written to disk or printed.
# =============================================================================
param(
    [switch]$SkipBuild,
    [switch]$Publish,
    [string]$NotesFile = ''
)

$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
[Console]::OutputEncoding = [Text.Encoding]::UTF8

$root = Split-Path -Parent $PSScriptRoot
$appDir = Join-Path $root 'MelodyPlayer'
$gradleFile = Join-Path $appDir 'app\build.gradle.kts'
$gradleText = Get-Content -Raw -Encoding UTF8 $gradleFile
$versionMatch = [regex]::Match($gradleText, 'versionName\s*=\s*"([^"]+)"')
$codeMatch = [regex]::Match($gradleText, 'versionCode\s*=\s*(\d+)')
if (-not $versionMatch.Success -or -not $codeMatch.Success) {
    throw "Cannot read versionName/versionCode from $gradleFile"
}
$version = $versionMatch.Groups[1].Value
$versionCode = $codeMatch.Groups[1].Value
$tag = "v$version"
Write-Host "Melody Player $version (versionCode $versionCode)"

if (-not $SkipBuild) {
    if (-not $env:JAVA_HOME) {
        $localJdk = Join-Path $root '.buildtools\jdk'
        if (Test-Path $localJdk) { $env:JAVA_HOME = $localJdk }
    }
    if (-not $env:ANDROID_HOME) {
        $localSdk = Join-Path $root '.buildtools\sdk'
        if (Test-Path $localSdk) { $env:ANDROID_HOME = $localSdk }
    }
    Write-Host "Running unit tests + assembleRelease ..."
    Push-Location $appDir
    try {
        & (Join-Path $appDir 'gradlew.bat') --no-daemon --console=plain testDebugUnitTest assembleRelease
        if ($LASTEXITCODE -ne 0) { throw "Gradle build failed (exit $LASTEXITCODE)" }
    } finally {
        Pop-Location
    }
}

$apkSrc = Join-Path $appDir 'app\build\outputs\apk\release\app-release.apk'
if (-not (Test-Path $apkSrc)) { throw "Release APK not found: $apkSrc" }
$distDir = Join-Path $appDir 'dist'
New-Item -ItemType Directory -Force -Path $distDir | Out-Null
$apkName = "Melody-Player-$version-release.apk"
$apkDst = Join-Path $distDir $apkName
Copy-Item $apkSrc $apkDst -Force
$apkSize = (Get-Item $apkDst).Length
$apkHash = (Get-FileHash -Algorithm SHA256 $apkDst).Hash.ToLower()

$mappingSrc = Join-Path $appDir 'app\build\outputs\mapping\release\mapping.txt'
if (-not (Test-Path $mappingSrc)) { throw "R8 mapping not found: $mappingSrc" }
$mapDir = Join-Path $root 'backup\mappings'
New-Item -ItemType Directory -Force -Path $mapDir | Out-Null
$mapName = "Melody-Player-$version-mapping.txt.gz"
$mapDst = Join-Path $mapDir $mapName
if (Test-Path $mapDst) { Remove-Item -Force $mapDst }
Add-Type -AssemblyName System.IO.Compression
$inStream = [IO.File]::OpenRead($mappingSrc)
$outStream = [IO.File]::Create($mapDst)
$gzip = New-Object IO.Compression.GZipStream($outStream, [IO.Compression.CompressionMode]::Compress)
try {
    $inStream.CopyTo($gzip)
} finally {
    $gzip.Dispose()
    $outStream.Dispose()
    $inStream.Dispose()
}
$mapSize = (Get-Item $mapDst).Length

Write-Host ""
Write-Host "APK      : $apkDst"
Write-Host "Size     : $apkSize bytes"
Write-Host "SHA256   : $apkHash"
Write-Host "Mapping  : $mapDst ($mapSize bytes gz)"
Write-Host ""

if (-not $Publish) {
    Write-Host "Next steps:"
    Write-Host "  1. Write release notes in tools\release-notes\$version.md"
    Write-Host "  2. Commit, tag and push: git tag -a $tag -m `"Melody Player $version`" && git push origin $tag"
    Write-Host "  3. Publish: powershell -ExecutionPolicy Bypass -File tools\release.ps1 -SkipBuild -Publish"
    exit 0
}

if (-not $NotesFile) {
    $candidate = Join-Path $PSScriptRoot "release-notes\$version.md"
    if (Test-Path $candidate) { $NotesFile = $candidate }
}
if (-not $NotesFile -or -not (Test-Path $NotesFile)) {
    throw "Release notes not found: pass -NotesFile or create tools\release-notes\$version.md"
}
$body = [string](Get-Content -Raw -Encoding UTF8 $NotesFile)
$repo = 'Sanye223/Melody-Player'
$releaseName = "Melody Player $version"

$credInput = "protocol=https`nhost=github.com`n`n"
$cred = $credInput | & git credential fill
if (-not $cred) { throw 'No GitHub credential found via git credential fill' }
$tokenLine = $cred | Where-Object { $_ -like 'password=*' } | Select-Object -First 1
if (-not $tokenLine) { throw 'No GitHub token found via git credential fill' }
$token = $tokenLine.Substring(9)

$headers = @{
    Authorization = "Bearer $token"
    Accept = 'application/vnd.github+json'
    'X-GitHub-Api-Version' = '2022-11-28'
    'User-Agent' = 'Melody-Release'
}

$payload = @{
    tag_name = $tag
    target_commitish = 'main'
    name = $releaseName
    body = $body
    draft = $false
    prerelease = $false
} | ConvertTo-Json -Depth 4
$payloadBytes = [Text.Encoding]::UTF8.GetBytes($payload)

$release = $null
try {
    $release = Invoke-RestMethod -Uri "https://api.github.com/repos/$repo/releases" -Method Post -Headers $headers -ContentType 'application/json; charset=utf-8' -Body $payloadBytes -TimeoutSec 60
    Write-Host "created release: $($release.html_url)"
} catch {
    $status = $_.Exception.Response.StatusCode.value__
    $detail = [string]$_.ErrorDetails.Message
    if ($detail.Length -gt 1000) { $detail = $detail.Substring(0, 1000) }
    if ($status -eq 422 -and $detail -match 'already_exists') {
        $release = Invoke-RestMethod -Uri "https://api.github.com/repos/$repo/releases/tags/$tag" -Headers $headers -TimeoutSec 60
        Write-Host "release already exists: $($release.html_url)"
    } else {
        throw "create release failed ($status): $detail"
    }
}

function Upload-ReleaseAsset {
    param(
        [object]$Release,
        [string]$Path,
        [string]$AssetName,
        [string]$ContentType
    )
    $existing = $Release.assets | Where-Object { $_.name -eq $AssetName }
    if ($existing) {
        Write-Host "asset already uploaded: $($existing.name) ($($existing.size) bytes)"
        return $existing
    }
    $uploadUrl = "https://uploads.github.com/repos/$repo/releases/$($Release.id)/assets?name=$AssetName"
    $asset = Invoke-RestMethod -Uri $uploadUrl -Method Post -Headers $headers -ContentType $ContentType -InFile $Path -TimeoutSec 300
    if (-not $asset.browser_download_url) { throw "Upload failed for $AssetName" }
    Write-Host "uploaded asset: $($asset.name) ($($asset.size) bytes) $($asset.browser_download_url)"
    return $asset
}

Upload-ReleaseAsset -Release $release -Path $apkDst -AssetName $apkName -ContentType 'application/vnd.android.package-archive' | Out-Null
Upload-ReleaseAsset -Release $release -Path $mapDst -AssetName $mapName -ContentType 'application/gzip' | Out-Null

$check = Invoke-RestMethod -Uri "https://api.github.com/repos/$repo/releases/tags/$tag" -Headers $headers -TimeoutSec 60
Write-Host "release id  : $($check.id)"
Write-Host "release url : $($check.html_url)"
Write-Host "tag / name  : $($check.tag_name) / $($check.name)"
Write-Host "assets      : $($check.assets | ForEach-Object { $_.name + ' ' + $_.size })"
