# Builds the Android app in phone\ with the SSD's shared build script (build-apk.ps1 at the SSD root).
# phone\app\build.gradle reads KEYSTORE_FILE, KEYSTORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD; the script sets them from home\keys\checkin\keystore.properties.
#   powershell -ExecutionPolicy Bypass -File scripts\build-apk.ps1            # signed release -> apps\Android app\Check-in\
#   powershell -ExecutionPolicy Bypass -File scripts\build-apk.ps1 -DebugApk  # test build, installs next to the real app
#   powershell -ExecutionPolicy Bypass -File scripts\build-apk.ps1 -Check     # shows what it would do
param([switch]$DebugApk, [switch]$KeepDaemon, [switch]$Check)
$shared = Join-Path $PSScriptRoot "..\..\..\build-apk.ps1"
if (-not (Test-Path $shared)) { throw "Shared build script not found at $shared (this repo must sit in <SSD>\github\)." }
& $shared -Project (Join-Path $PSScriptRoot "..\phone") -App "Check-in" -Signing env-vars -KeysName checkin -DebugApk:$DebugApk -KeepDaemon:$KeepDaemon -Check:$Check
exit $LASTEXITCODE
