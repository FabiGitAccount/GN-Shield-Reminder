# Installs JDK 17 and the Android SDK for the current user (no admin rights needed).
# Existing installations are reused. The Android licences are shown for you to accept.
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

$project = Split-Path $PSScriptRoot -Parent
$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$jdkRoot = "$env:LOCALAPPDATA\Android\jdk"
$temp = Join-Path $env:TEMP ("gnshield-" + [guid]::NewGuid())
New-Item -ItemType Directory -Force $temp, $sdk, $jdkRoot | Out-Null

try {
    $jdk = Get-ChildItem $jdkRoot -Directory -Filter 'jdk-17*' | Select-Object -First 1
    if (-not $jdk) {
        Write-Host 'Downloading JDK 17 ...'
        $url = 'https://aka.ms/download-jdk/microsoft-jdk-17-windows-x64.zip'
        Invoke-WebRequest -UseBasicParsing $url -OutFile "$temp\jdk.zip"
        Expand-Archive "$temp\jdk.zip" $jdkRoot
        $jdk = Get-ChildItem $jdkRoot -Directory -Filter 'jdk-17*' | Select-Object -First 1
    }
    $env:JAVA_HOME = $jdk.FullName
    [Environment]::SetEnvironmentVariable('JAVA_HOME', $jdk.FullName, 'User')

    $manager = "$sdk\cmdline-tools\latest\bin\sdkmanager.bat"
    if (-not (Test-Path $manager)) {
        Write-Host 'Downloading Android command line tools ...'
        $url = 'https://dl.google.com/android/repository/commandlinetools-win-13114758_latest.zip'
        Invoke-WebRequest -UseBasicParsing $url -OutFile "$temp\tools.zip"
        Expand-Archive "$temp\tools.zip" "$temp\tools"
        New-Item -ItemType Directory -Force "$sdk\cmdline-tools" | Out-Null
        Move-Item "$temp\tools\cmdline-tools" "$sdk\cmdline-tools\latest"
    }

    & $manager "--sdk_root=$sdk" --licenses
    & $manager "--sdk_root=$sdk" 'platform-tools' 'platforms;android-36' 'build-tools;35.0.0'
    if ($LASTEXITCODE -ne 0) { throw 'Installing the Android SDK failed.' }

    $path = $sdk -replace '\\', '/' -replace ':', '\:'
    [IO.File]::WriteAllText("$project\local.properties", "sdk.dir=$path`n")
    Write-Host ''
    Write-Host 'Done. Please close VS Code completely and open it again.'
}
finally {
    Remove-Item -Recurse -Force $temp
}
