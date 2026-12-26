# Builds the app, installs it on the connected phone and opens it.
$ErrorActionPreference = 'Stop'
$project = Split-Path $PSScriptRoot -Parent
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"

& "$project\gradlew.bat" -p $project installDebug
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

& $adb shell am start -W -n app.gnshield.reminder/.MainActivity
exit $LASTEXITCODE
