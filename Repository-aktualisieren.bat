@echo off
setlocal
cd /d "%~dp0"
echo FahrzeugCockpit - Repository aktualisieren
where pwsh.exe >nul 2>&1
if errorlevel 1 (
    powershell.exe -NoProfile -File "%~dp0tools\Publish-Repository.ps1"
) else (
    pwsh.exe -NoProfile -File "%~dp0tools\Publish-Repository.ps1"
)
set "publish_result=%ERRORLEVEL%"
echo.
if not "%publish_result%"=="0" echo Aktualisierung fehlgeschlagen. Bitte die Meldung oben beachten.
pause
exit /b %publish_result%
