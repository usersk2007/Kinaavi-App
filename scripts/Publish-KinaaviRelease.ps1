#requires -Version 5.1
<#
  Publish-KinaaviRelease.ps1
  --------------------------
  Builds the PROD release APK with the low-RAM Gradle settings, uploads it to the
  EXISTING GitHub repo (usersk2007/Kinaavi-App) as Release v<version>, then DELETES
  every local APK (staged copy + Gradle outputs). No APK is kept on any disk.

  The APK must exist briefly for Gradle to build it and `gh` to upload it; it is
  removed immediately after a successful upload.

  Usage:
    powershell -ExecutionPolicy Bypass -File scripts\Publish-KinaaviRelease.ps1
    powershell -ExecutionPolicy Bypass -File scripts\Publish-KinaaviRelease.ps1 -Version 0.10.21 -NotesFile RELEASE_NOTES.md
    powershell -ExecutionPolicy Bypass -File scripts\Publish-KinaaviRelease.ps1 -Draft        # upload as draft first
    powershell -ExecutionPolicy Bypass -File scripts\Publish-KinaaviRelease.ps1 -SkipBuild   # reuse existing APK
#>
[CmdletBinding()]
param(
    [string]$Version,
    [string]$NotesFile,
    [switch]$SkipBuild,
    [switch]$Draft
)

$ErrorActionPreference = 'Stop'
$Repo = Split-Path -Parent $PSScriptRoot
Set-Location $Repo

if (-not $Version) {
    $gradleKts = Get-Content (Join-Path $Repo 'build.gradle.kts') -Raw
    $m = [regex]::Match($gradleKts, 'kinaaviVersionName\s*=\s*"([^"]+)"')
    if (-not $m.Success) { throw 'Could not read kinaaviVersionName from build.gradle.kts; pass -Version.' }
    $Version = $m.Groups[1].Value
}
$Tag = "v$Version"
$AssetName = "app-universal-v$Version.apk"   # starts with app- (updater filter) + 'universal'

Write-Host "==> Kinaavi release $Tag  (repo: $Repo)" -ForegroundColor Cyan

if (-not $SkipBuild) {
    Write-Host "==> Building :app:assembleProdRelease (low RAM, one worker)..." -ForegroundColor Cyan
    # One worker + capped heaps (gradle.properties already caps Gradle/Kotlin).
    & .\gradlew.bat :app:assembleProdRelease `
        --project-cache-dir="D:\kinaavi-build\pcache" `
        --no-daemon -Dorg.gradle.workers.max=1
    if ($LASTEXITCODE -ne 0) { throw 'Release build failed.' }
}

# Locate produced APKs in either the default location or the init-script redirect (D:\kinaavi-build*).
$searchRoots = @(
    (Join-Path $Repo 'app\build\outputs\apk'),
    'D:\kinaavi-build_app\outputs\apk',
    'D:\kinaavi-build'
) | Where-Object { Test-Path $_ } | Select-Object -Unique

$apks = foreach ($root in $searchRoots) {
    Get-ChildItem -Path $root -Recurse -Filter '*.apk' -ErrorAction SilentlyContinue
}
$apks = $apks | Sort-Object FullName -Unique
if (-not $apks) { throw 'No release APK found after build.' }

# Prefer an unsigned? No — prefer release + universal, else the largest release APK.
$apk = $apks |
    Where-Object { $_.FullName -match 'release' -and $_.Name -match 'universal' } | Select-Object -First 1
if (-not $apk) { $apk = $apks | Where-Object { $_.FullName -match 'release' } | Sort-Object Length -Descending | Select-Object -First 1 }
if (-not $apk) { $apk = $apks | Sort-Object Length -Descending | Select-Object -First 1 }

# Stage under TEMP with the exact updater-friendly asset name.
$stage = Join-Path $env:TEMP $AssetName
Copy-Item $apk.FullName $stage -Force
Write-Host "==> Selected $($apk.Name) ($([math]::Round((Get-Item $stage).Length/1MB,1)) MB) -> $AssetName" -ForegroundColor Cyan

# Ensure gh targets the right repo even if the local remote differs.
$ghRepo = 'usersk2007/Kinaavi-App'
$ghArgs = @('release','create',$Tag,$stage,'--repo',$ghRepo,'--title',"Kinaavi $Tag")
if ($NotesFile -and (Test-Path $NotesFile)) { $ghArgs += @('--notes-file', (Resolve-Path $NotesFile).Path) }
else { $ghArgs += '--generate-notes' }
if ($Draft) { $ghArgs += '--draft' }

Write-Host "==> Publishing $Tag to GitHub ($ghRepo)..." -ForegroundColor Cyan
& gh @ghArgs
if ($LASTEXITCODE -ne 0) { throw 'gh release create failed (APK kept at: ' + $stage + ').' }

Write-Host "==> Uploaded. Removing ALL local APK copies..." -ForegroundColor Yellow
Remove-Item $stage -Force -ErrorAction SilentlyContinue
foreach ($a in $apks) { Remove-Item $a.FullName -Force -ErrorAction SilentlyContinue }
Get-ChildItem 'D:\kinaavi-build' -Recurse -Filter '*.apk' -ErrorAction SilentlyContinue |
    Remove-Item -Force -ErrorAction SilentlyContinue

Write-Host "DONE: $Tag is live on GitHub; no APK remains on local disk." -ForegroundColor Green
Write-Host "Updater reads: https://api.github.com/repos/$ghRepo/releases/latest (assets must start with 'app-')."
