# Keep the downloadable APK and its small public version manifest together.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$projectPath = Split-Path -Parent $PSScriptRoot
$directory = Join-Path $projectPath 'APK'
$apk = Join-Path $directory 'FahrzeugCockpit.apk'
$manifest = Join-Path $directory 'version.json'
$metadataPath = Join-Path $projectPath 'app/build/outputs/apk/debug/output-metadata.json'
$project = Get-Content -LiteralPath (Join-Path $projectPath 'app/build.gradle.kts') -Raw -Encoding UTF8
$nameMatch = [regex]::Match($project, 'versionName\s*=\s*"([^"]+)"')
$codeMatch = [regex]::Match($project, 'versionCode\s*=\s*(\d+)')
if (-not $nameMatch.Success -or -not $codeMatch.Success) { throw 'Projektversion fehlt.' }
$name = $nameMatch.Groups[1].Value
$code = [long]$codeMatch.Groups[1].Value
$url = 'https://raw.githubusercontent.com/hf54de/FahrzeugCockpit/main/APK/FahrzeugCockpit.apk'
if (Test-Path -LiteralPath $metadataPath) {
    $metadata = Get-Content -LiteralPath $metadataPath -Raw -Encoding UTF8 | ConvertFrom-Json
    if ($metadata.applicationId -ne 'de.stellantisapp' -or @($metadata.elements).Count -ne 1) { throw 'APK-Metadaten passen nicht zu FahrzeugCockpit.' }
    $element = @($metadata.elements)[0]
    if ([string]$element.versionName -ne $name -or [long]$element.versionCode -ne $code) { throw 'APK und Projektversion stimmen nicht ueberein. Bitte zuerst eine aktuelle APK bauen.' }
    $buildDirectory = Split-Path -Parent $metadataPath
    $buildRoot = [IO.Path]::GetFullPath($buildDirectory) + [IO.Path]::DirectorySeparatorChar
    $builtApk = [IO.Path]::GetFullPath((Join-Path $buildDirectory ([string]$element.outputFile)))
    if (-not $builtApk.StartsWith($buildRoot,[StringComparison]::OrdinalIgnoreCase) -or [IO.Path]::GetExtension($builtApk) -ne '.apk' -or -not (Test-Path -LiteralPath $builtApk)) { throw 'Lokale APK fehlt oder liegt ausserhalb des Build-Verzeichnisses.' }
    if (-not (Test-Path -LiteralPath $directory)) { New-Item -ItemType Directory -Path $directory | Out-Null }
    $hash = (Get-FileHash -LiteralPath $builtApk -Algorithm SHA256).Hash.ToLowerInvariant()
    if (-not (Test-Path -LiteralPath $apk) -or (Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLowerInvariant() -ne $hash) { Copy-Item -LiteralPath $builtApk -Destination $apk -Force }
} else {
    if (-not (Test-Path -LiteralPath $apk) -or -not (Test-Path -LiteralPath $manifest)) { throw 'APK oder Versionsdatei fehlt. Bitte zuerst eine APK bauen.' }
    $existing = Get-Content -LiteralPath $manifest -Raw -Encoding UTF8 | ConvertFrom-Json
    $hash = (Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLowerInvariant()
    if ([string]$existing.versionName -ne $name -or [long]$existing.versionCode -ne $code -or [string]$existing.sha256 -ne $hash -or [string]$existing.apkUrl -ne $url) { throw 'Die vorhandene APK und Versionsdatei passen nicht zum Projekt. Bitte zuerst eine APK bauen.' }
}
$value = [ordered]@{ versionCode = $code; versionName = $name; apkUrl = $url; sha256 = $hash }
$notesPath = Join-Path $projectPath 'app/src/main/assets/update-notes.json'
if (Test-Path -LiteralPath $notesPath) {
    $release = Get-Content -LiteralPath $notesPath -Raw -Encoding UTF8 | ConvertFrom-Json
    if ([long]$release.versionCode -ne $code -or [string]$release.versionName -ne $name) { throw 'Aenderungsinfo passt nicht zur Projektversion. Bitte update-notes.json aktualisieren.' }
    $notes = [ordered]@{}
    foreach ($language in @('de','en')) {
        $lines = @($release.notes.$language)
        if ($lines.Count -lt 1 -or $lines.Count -gt 5) { throw 'Aenderungsinfo muss ein bis fuenf kurze Punkte je Sprache enthalten.' }
        foreach ($line in $lines) {
            if ($line -isnot [string] -or [string]::IsNullOrWhiteSpace($line) -or $line.Length -gt 300 -or $line -match '[\x00-\x1f\x7f]') { throw 'Aenderungsinfo enthaelt einen ungueltigen Text.' }
        }
        $notes[$language] = $lines
    }
    $value['notes'] = $notes
}
$json = ($value | ConvertTo-Json -Depth 6) + "`n"
[IO.File]::WriteAllText($manifest,$json,[Text.UTF8Encoding]::new($false))
Write-Host ('APK und Versionsdatei bereit: FahrzeugCockpit ' + $name)
