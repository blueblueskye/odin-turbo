# One-time setup: Android SDK command-line tools + packages (no Android Studio).
# Downloads only from dl.google.com and checks the SHA-1 from Google's repository XML.
$ErrorActionPreference = 'Stop'

$Sdk      = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$ZipName  = 'commandlinetools-win-17093898_latest.zip'   # cmdline-tools 24.0
$ZipUrl   = "https://dl.google.com/android/repository/$ZipName"
$ZipSha1  = '967ec3b35648fec8bb5720e2745b04073767a1ce'
$Packages = @('platform-tools', 'platforms/android-37.0', 'platforms/android-37.2', 'build-tools/37.0.0')  # 37.2: Compose 1.13 needs compileSdk 37.1+

$sdkManager = Join-Path $Sdk 'cmdline-tools\latest\bin\sdkmanager.bat'

if (-not (Test-Path $sdkManager)) {
    $dl = Join-Path $env:TEMP ("odin-sdk-" + [guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $dl | Out-Null
    $zip = Join-Path $dl $ZipName
    Write-Host "Downloading $ZipUrl ..."
    curl.exe -L --fail -o $zip $ZipUrl   # much faster than Invoke-WebRequest on PS 5.1
    if ($LASTEXITCODE -ne 0) { throw "Download failed ($LASTEXITCODE)" }
    $hash = (Get-FileHash -Algorithm SHA1 $zip).Hash.ToLower()
    if ($hash -ne $ZipSha1) { throw "SHA-1 mismatch: $hash" }
    Write-Host "SHA-1 OK. Extracting..."
    Expand-Archive -Path $zip -DestinationPath $dl
    $latest = Join-Path $Sdk 'cmdline-tools\latest'
    New-Item -ItemType Directory -Force -Path (Split-Path $latest) | Out-Null
    Move-Item (Join-Path $dl 'cmdline-tools') $latest
    Remove-Item -Recurse -Force $dl
}

# Environment variable for this user (persists) and this shell.
[Environment]::SetEnvironmentVariable('ANDROID_HOME', $Sdk, 'User')
$env:ANDROID_HOME = $Sdk

# cmdline-tools 24+ ships the new "android" CLI; sdkmanager is only a deprecated shim.
# New package names use "/" instead of ";".
$android = Join-Path $Sdk 'cmdline-tools\latest\bin\android.exe'

Write-Host "Installing: $($Packages -join ', ')"
foreach ($p in $Packages) {
    & $android --no-metrics --sdk=$Sdk sdk install $p
    if ($LASTEXITCODE -ne 0) { throw "android sdk install $p failed ($LASTEXITCODE)" }
}

& $android --no-metrics --sdk=$Sdk sdk list
Write-Host "SETUP-SDK DONE"
