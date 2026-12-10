param([string]$CommitMessage = '', [switch]$CheckOnly)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$projectPath = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectPath

function Invoke-ProjectGit {
    param([Parameter(ValueFromRemainingArguments = $true)][string[]]$GitArguments)
    & git @GitArguments
    if ($LASTEXITCODE -ne 0) { throw 'Ein Git-Schritt ist fehlgeschlagen. Es wird nicht automatisch zusammengefuehrt oder ueberschrieben.' }
}

try {
    if (-not (Get-Command git -ErrorAction SilentlyContinue)) { throw 'Git fuer Windows ist nicht installiert oder nicht im Suchpfad.' }
    if (-not (Test-Path -LiteralPath (Join-Path $projectPath '.git'))) { throw 'Dieser Ordner ist noch kein Git-Repository.' }
    $origin = & git remote get-url origin
    if ($LASTEXITCODE -ne 0 -or $origin -ne 'https://github.com/hf54de/FahrzeugCockpit.git') { throw 'Das konfigurierte Ziel ist nicht das erwartete FahrzeugCockpit-Repository.' }
    $branch = & git branch --show-current
    if ($LASTEXITCODE -ne 0 -or $branch -ne 'main') { throw 'Bitte zuerst auf den Hauptzweig main wechseln.' }
    if ((Test-Path -LiteralPath '.git/rebase-merge') -or (Test-Path -LiteralPath '.git/rebase-apply') -or (Test-Path -LiteralPath '.git/MERGE_HEAD')) { throw 'Es ist noch ein Merge oder Rebase offen. Bitte zuerst abschliessen.' }

    # Prepare matching APK and version information in the same commit.
    & (Join-Path $PSScriptRoot 'Write-UpdateMetadata.ps1')

    # Only the project paths below are staged. Local diagnostics and configuration remain ignored.
    $paths = @('.gitignore', '.gitattributes', 'README.md', 'COPYRIGHT.md', 'THIRD_PARTY_NOTICES.md', 'Repository-aktualisieren.bat', 'screenshots', 'APK', 'app', 'gradle', 'gradlew', 'gradlew.bat', 'gradle.properties', 'settings.gradle.kts', 'build.gradle.kts', 'build.ps1', 'prepare-test-dependencies.ps1', 'test-libs', 'licenses', 'tools/device_tests.py', 'tools/session_lifecycle_tests.py', 'tools/Publish-Repository.ps1', 'tools/Write-UpdateMetadata.ps1')
    Write-Host "1. Projektdateien vorbereiten und pruefen ..."
    Invoke-ProjectGit add -- @paths

    $staged = @(& git -c core.quotepath=false diff --cached --name-only)
    if ($LASTEXITCODE -ne 0) { throw 'Die vorbereiteten Dateien konnten nicht geprueft werden.' }
    $tracked = @(& git -c core.quotepath=false ls-files)
    if ($LASTEXITCODE -ne 0) { throw 'Die Dateiliste konnte nicht gelesen werden.' }
    $forbidden = '(^|/)(build|\.gradle|\.idea|\.vscode|docs|dist|reference|test-repository|\.local-preparation|__pycache__)/|(^|/)local\.properties$|(^|/)\.env($|\.)|\.(log|jks|keystore|p12|pfx|pem|key|db|sqlite|sqlite3|pyc)$|^app/src/main/assets/opel\.json$|^tools/Repair-CodexSandbox\.ps1$'
    foreach ($relative in $tracked) { if (($relative -match '\.apk$' -and $relative -ne 'APK/FahrzeugCockpit.apk') -or $relative -match $forbidden) { throw ('Ausgeschlossene lokale Datei in Git gefunden: ' + $relative) } }

    $sensitiveValues = New-Object 'System.Collections.Generic.List[string]'
    $configPath = Join-Path $projectPath 'app/src/main/assets/opel.json'
    if (Test-Path -LiteralPath $configPath) {
        $localConfig = Get-Content -LiteralPath $configPath -Raw -Encoding UTF8 | ConvertFrom-Json
        foreach ($region in $localConfig.configs.PSObject.Properties) {
            foreach ($key in @('client_id', 'client_secret')) {
                $value = [string]$region.Value.$key
                if ($value -and -not $value.StartsWith('YOUR_')) { $sensitiveValues.Add($value) }
            }
        }
    }
    # Examine the staged blob, not a possibly different working copy. Never print its contents.
    foreach ($relative in $tracked) {
        if ($relative -match '\.(png|jar|aar|apk)$') { continue }
        $blob = (& git show (':' + $relative)) -join "`n"
        if ($LASTEXITCODE -ne 0) { throw ('Dateipruefung fehlgeschlagen: ' + $relative) }
        foreach ($value in $sensitiveValues) { if ($blob.IndexOf($value, [StringComparison]::Ordinal) -ge 0) { throw ('API-Konfigurationswert in einer Git-Datei gefunden: ' + $relative) } }
        if ($blob -match '(gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}|-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----)') { throw ('Moegliche Zugangsdaten in einer Git-Datei gefunden: ' + $relative) }
    }
    & git diff --cached --quiet
    $difference = $LASTEXITCODE
    if ($difference -gt 1) { throw 'Git konnte den Aenderungsstand nicht pruefen.' }
    Invoke-ProjectGit diff --cached --check
    if ($CheckOnly) { Write-Host 'Pruefung erfolgreich. Kein Commit erstellt und nichts hochgeladen.' -ForegroundColor Green; exit 0 }
    if ($difference -eq 1) {
        Invoke-ProjectGit diff --cached --check
        Write-Host '2. Commit-Beschreibung eingeben und Commit erstellen ...'
        if ([String]::IsNullOrWhiteSpace($CommitMessage)) { $CommitMessage = Read-Host 'Commit-Beschreibung eingeben (leer = abbrechen)' }
        if ([String]::IsNullOrWhiteSpace($CommitMessage)) { throw 'Keine Commit-Beschreibung eingegeben. Es wurde nichts hochgeladen.' }
        Invoke-ProjectGit commit -m $CommitMessage
    } else { Write-Host 'Keine neuen Dateiaenderungen. Vorhandene lokale Commits werden trotzdem uebertragen.' }
    Write-Host '3. Zu GitHub hochladen ...'
    Invoke-ProjectGit push -u origin main
    Write-Host 'Fertig: https://github.com/hf54de/FahrzeugCockpit' -ForegroundColor Green
    exit 0
} catch {
    Write-Host ('Abgebrochen: ' + $_.Exception.Message) -ForegroundColor Red
    Write-Host 'Lokale Aenderungen bleiben erhalten. Es erfolgt kein erzwungener Upload.'
    exit 1
}
