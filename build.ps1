# Builds Minicoy Connect with every cache and temp file on D:.
# Usage:  .\build.ps1                 -> debug APK
#         .\build.ps1 installDebug    -> build + install on a USB-connected phone
#         .\build.ps1 assembleRelease -> release APK (signing set up in M6)
param([string]$Task = "assembleDebug")

$env:GRADLE_USER_HOME  = "D:\AndroidDev\gradle"
$env:ANDROID_USER_HOME = "D:\AndroidDev\android"
$env:ANDROID_HOME      = "D:\AndroidDev\sdk"
$env:TEMP              = "D:\AndroidDev\tmp"
$env:TMP               = "D:\AndroidDev\tmp"
$env:GRADLE_OPTS       = "-Djava.io.tmpdir=D:\AndroidDev\tmp"

Set-Location $PSScriptRoot
& .\gradlew.bat $Task --console=plain
if ($LASTEXITCODE -eq 0 -and $Task -eq "assembleDebug") {
    Write-Host "APK: $PSScriptRoot\app\build\outputs\apk\debug\app-debug.apk"
}
exit $LASTEXITCODE
