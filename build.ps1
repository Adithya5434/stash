# Builds the APK (an optimised build, signed with the local debug key), keeping every cache and temp file off the C: drive.
# Usage:  .\build.ps1            (offline)
#         .\build.ps1 -Online    (let Gradle download missing libraries)
param([switch]$Online)

$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot"
$build = Join-Path $PSScriptRoot ".build-env"
foreach ($d in "gradle", "tmp", "android") { New-Item -ItemType Directory -Force "$build\$d" | Out-Null }
$env:GRADLE_USER_HOME = "$build\gradle"
$env:GRADLE_RO_DEP_CACHE = "$env:USERPROFILE\.gradle\caches"
$env:ANDROID_USER_HOME = "$build\android"
$env:TEMP = "$build\tmp"
$env:TMP = "$build\tmp"

$gradle = Get-ChildItem "$env:USERPROFILE\.gradle\wrapper\dists\gradle-8.13-bin\*\gradle-8.13\bin\gradle.bat" | Select-Object -First 1
$gradleArgs = @("-p", $PSScriptRoot, "assembleRelease", "--no-daemon", "-Djava.io.tmpdir=$build\tmp")
if (-not $Online) { $gradleArgs += "--offline" }
& $gradle.FullName @gradleArgs
