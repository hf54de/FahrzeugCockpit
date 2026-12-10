param([switch]$Offline, [switch]$DeviceTests, [switch]$ApkOnly, [switch]$AutomationTests, [switch]$ConnectionTests, [switch]$ReportTests, [switch]$HistoryTests, [switch]$AuthTests, [switch]$LanguageTests, [switch]$UpdateTests)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
if (-not (Test-Path -LiteralPath "$env:JAVA_HOME\bin\java.exe")) {
    throw 'Android Studio JBR fehlt. JAVA_HOME in build.ps1 anpassen.'
}
$env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
$buildArgs = if ($ApkOnly) { @('--no-daemon', ':app:assembleDebug') } else { @('--no-daemon', ':app:testDebugUnitTest', ':app:lintDebug', ':app:assembleDebug') }
if ($AutomationTests) { $buildArgs = @('--no-daemon', ':app:testDebugUnitTest', '--tests', 'de.stellantisapp.ChargeLimitPolicyTest', '--tests', 'de.stellantisapp.StopRetryPolicyTest', ':app:assembleDebug') }
if ($ConnectionTests) { $buildArgs = @('--no-daemon', ':app:testDebugUnitTest', '--tests', 'de.stellantisapp.RemoteConnectionCloseTest', ':app:assembleDebug') }
if ($ReportTests) { $buildArgs = @('--no-daemon', ':app:testDebugUnitTest', '--tests', 'de.stellantisapp.CrashReportHistoryTest', ':app:assembleDebug') }
if ($HistoryTests) { $buildArgs = @('--no-daemon', ':app:testDebugUnitTest', '--tests', 'de.stellantisapp.HistoryRangeTest', '--tests', 'de.stellantisapp.HistorySelectionTest', ':app:assembleDebug') }
if ($AuthTests) { $buildArgs = @('--no-daemon', ':app:testDebugUnitTest', '--tests', 'de.stellantisapp.AuthFailurePolicyTest', '--tests', 'de.stellantisapp.StellantisClientTest', ':app:assembleDebug') }
if ($LanguageTests) { $buildArgs = @('--no-daemon', ':app:testDebugUnitTest', '--tests', 'de.stellantisapp.AppTextTest', '--tests', 'de.stellantisapp.HistoryRangeTest', '--tests', 'de.stellantisapp.HistorySelectionTest', ':app:assembleDebug') }
if ($UpdateTests) { $buildArgs = @('--no-daemon', ':app:testDebugUnitTest', '--tests', 'de.stellantisapp.UpdateInfoTest', ':app:assembleDebug') }
if ($DeviceTests -and -not $ApkOnly) { $buildArgs += ':app:assembleDebugAndroidTest' }
if ($Offline) { $buildArgs += '--offline' }
# Avoid probing unrelated/removable drives for the optional file-system watcher.
$buildArgs += '--no-watch-fs'
& "$PSScriptRoot\gradlew.bat" @buildArgs
if ($LASTEXITCODE -ne 0) { throw "Android-Build fehlgeschlagen ($LASTEXITCODE)." }
New-Item -ItemType Directory -Path (Join-Path $PSScriptRoot 'dist') -Force | Out-Null
$apkMetadata = Get-Content -LiteralPath "$PSScriptRoot\app\build\outputs\apk\debug\output-metadata.json" -Raw | ConvertFrom-Json
$apkVersion = $apkMetadata.elements[0].versionName
$apkDestination = Join-Path "$PSScriptRoot\dist" "FahrzeugCockpit-$apkVersion.apk"
Copy-Item -LiteralPath "$PSScriptRoot\app\build\outputs\apk\debug\app-debug.apk" -Destination $apkDestination -Force
Get-FileHash -LiteralPath $apkDestination -Algorithm SHA256
& (Join-Path $PSScriptRoot 'tools/Write-UpdateMetadata.ps1')
if ($DeviceTests -and -not $ApkOnly) {
    & python "$PSScriptRoot\tools\device_tests.py"
    if ($LASTEXITCODE -ne 0) { throw 'Android-Gerätetests fehlgeschlagen.' }
}
