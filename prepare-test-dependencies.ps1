$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
# Project-local copies of three Android-test-only artifacts. Windows HTTPS
# uses the OS trust store; no Java or system certificate settings are changed.
$artifacts = @(
    @{ Path='androidx/lifecycle/lifecycle-common/2.3.1'; Name='lifecycle-common-2.3.1'; Extension='jar' },
    @{ Path='androidx/annotation/annotation/1.2.0'; Name='annotation-1.2.0'; Extension='jar' },
    @{ Path='androidx/annotation/annotation-experimental/1.1.0'; Name='annotation-experimental-1.1.0'; Extension='aar' }
)
foreach ($artifact in $artifacts) {
    $directory = Join-Path "$PSScriptRoot\test-repository" $artifact.Path
    New-Item -ItemType Directory -Path $directory -Force | Out-Null
    foreach ($extension in @('pom', $artifact.Extension)) {
        $filename = "$($artifact.Name).$extension"
        $target = Join-Path $directory $filename
        if (-not (Test-Path -LiteralPath $target)) {
            Invoke-WebRequest -Uri "https://dl.google.com/dl/android/maven2/$($artifact.Path)/$filename" -OutFile $target
        }
        Get-FileHash -LiteralPath $target -Algorithm SHA256
    }
}
