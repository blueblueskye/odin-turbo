# One-time: create the key that signs release APKs. keytool asks for a password.
# KEEP THE FILE AND THE PASSWORD SAFE, AND BACK THEM UP. Android only installs an update that is
# signed with the same key; if it is lost, users must uninstall the app and lose their settings.
$ErrorActionPreference = 'Stop'
$Keystore = Join-Path $env:USERPROFILE '.android\odin-turbo-release.jks'   # outside the repo on purpose
if (Test-Path $Keystore) { throw "$Keystore already exists. Not overwriting it." }
New-Item -ItemType Directory -Force (Split-Path $Keystore) | Out-Null
$keytool = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\keytool.exe' } else { 'keytool' }
& $keytool -genkeypair -keystore $Keystore -alias odin-turbo -keyalg RSA -keysize 4096 -validity 10000 -dname 'CN=Odin Turbo'
if ($LASTEXITCODE) { throw 'keytool failed' }
Write-Host "Created $Keystore. Back it up now."
