# Build the signed release APK into dist\ with its SHA-256. Asks for the keystore password.
#   .\scripts\build-release.ps1
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot
if (-not $env:ODIN_TURBO_KEYSTORE) { $env:ODIN_TURBO_KEYSTORE = Join-Path $env:USERPROFILE '.android\odin-turbo-release.jks' }
if (-not (Test-Path $env:ODIN_TURBO_KEYSTORE)) { throw 'No keystore. Run scripts\create-keystore.ps1 first.' }
$asked = $false
if (-not $env:ODIN_TURBO_KEYSTORE_PASSWORD) {
    $secure = Read-Host 'Keystore password' -AsSecureString
    $env:ODIN_TURBO_KEYSTORE_PASSWORD = [Net.NetworkCredential]::new('', $secure).Password
    $asked = $true
}
try {
    Push-Location $root
    cmd /c ".\gradlew.bat assembleRelease --console=plain -q"
    if ($LASTEXITCODE) { throw 'Gradle build failed' }
} finally {
    Pop-Location
    if ($asked) { Remove-Item Env:ODIN_TURBO_KEYSTORE_PASSWORD }
}

$version = [regex]::Match([IO.File]::ReadAllText("$root\app\build.gradle.kts"), 'versionName = "([^"]+)"').Groups[1].Value
$dist = Join-Path $root 'dist'
New-Item -ItemType Directory -Force $dist | Out-Null
$apk = Join-Path $dist "OdinTurbo-v$version.apk"
Copy-Item "$root\app\build\outputs\apk\release\app-release.apk" $apk -Force

$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
& "$sdk\build-tools\37.0.0\apksigner.bat" verify --print-certs $apk
if ($LASTEXITCODE) { throw 'The APK is not signed correctly' }

$hash = (Get-FileHash $apk -Algorithm SHA256).Hash.ToLower()
[IO.File]::WriteAllText("$apk.sha256", "$hash  $(Split-Path $apk -Leaf)`n")
Write-Host "RELEASE DONE: $apk"
Write-Host "SHA-256: $hash"
