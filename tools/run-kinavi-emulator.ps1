$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$localProps = Get-Content -LiteralPath (Join-Path $root 'local.properties')
$sdkLine = $localProps | Where-Object { $_ -like 'sdk.dir=*' } | Select-Object -First 1
$sdkRaw = ($sdkLine -split '=', 2)[1].Trim()
$sdk = $sdkRaw -replace '\\\\', '\' -replace '\\:', ':'
Write-Output "SDK: $sdk"

$sdkmanager = Join-Path $sdk 'cmdline-tools\latest\bin\sdkmanager.bat'
$avdmanager = Join-Path $sdk 'cmdline-tools\latest\bin\avdmanager.bat'
$emulatorExe = Join-Path $sdk 'emulator\emulator.exe'
$adb = Join-Path $sdk 'platform-tools\adb.exe'

$image = 'system-images;android-35;google_apis;x86_64'
Write-Output 'Accepting SDK licenses...'
$answers = ('y' * 40) -join "`n"
$answers | & $sdkmanager --licenses | Out-Null

Write-Output "Installing emulator, platform-tools and $image ..."
& $sdkmanager --install 'emulator' 'platform-tools' $image
if ($LASTEXITCODE -ne 0) {
    $image = 'system-images;android-34;google_apis;x86_64'
    Write-Output "Android 35 image unavailable, falling back to $image ..."
    & $sdkmanager --install 'emulator' 'platform-tools' $image
    if ($LASTEXITCODE -ne 0) { throw 'SDK package installation failed.' }
}

$avdName = 'kinaavi_' + ($image -split ';')[1].Replace('android-', 'api')
$avdList = & $avdmanager list avd
if ($avdList -notmatch $avdName) {
    Write-Output "Creating AVD $avdName ..."
    & $avdmanager create avd -n $avdName -k $image -d 'pixel_6' --force
    if ($LASTEXITCODE -ne 0) { throw 'AVD creation failed.' }
} else {
    Write-Output "AVD $avdName already exists."
}

Write-Output 'Launching emulator...'
Start-Process -FilePath $emulatorExe -ArgumentList "-avd $avdName -no-boot-anim"
& $adb wait-for-device
$booted = $false
for ($i = 0; $i -lt 60; $i++) {
    Start-Sleep -Seconds 5
    $bootProp = & $adb shell getprop sys.boot_completed
    if ($bootProp -match '1') { $booted = $true; break }
    Write-Output 'Waiting for emulator boot...'
}
if (-not $booted) { throw 'Emulator did not finish booting within 5 minutes.' }
Write-Output 'Emulator booted.'

Write-Output 'Building devDebug APK...'
Set-Location -LiteralPath $root
& .\gradlew.bat assembleDevDebug
if ($LASTEXITCODE -ne 0) { throw 'APK build failed.' }
$apk = Get-ChildItem -LiteralPath (Join-Path $root 'app\build\outputs\apk\dev\debug') -Filter '*.apk' -File |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $apk) { throw 'Built APK not found.' }
Write-Output "Installing $($apk.FullName) ..."
& $adb install -r $apk.FullName
& $adb shell am start -n 'com.dev.kinaavi/com.music.kinaavi.MainActivity'
Write-Output 'Kinaavi launched in emulator.'
