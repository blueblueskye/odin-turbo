# Build the KeyTest APK with plain build-tools (no Gradle): javac -> d8 -> aapt2 -> zipalign -> apksigner.
$ErrorActionPreference = 'Stop'
$here = $PSScriptRoot
$sdk  = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { [Environment]::GetEnvironmentVariable('ANDROID_HOME', 'User') }
$bt   = Join-Path $sdk 'build-tools\37.0.0'
$jar  = Join-Path $sdk 'platforms\android-37.0\android.jar'
$out  = Join-Path $here 'build'
Remove-Item -Recurse -Force $out -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force "$out\classes", "$out\dex" | Out-Null

$src = @(Get-ChildItem -Recurse "$here\src" -Filter *.java | ForEach-Object FullName)
javac --release 11 -classpath $jar -d "$out\classes" @src
if ($LASTEXITCODE) { throw 'javac failed' }

$classes = @(Get-ChildItem -Recurse "$out\classes" -Filter *.class | ForEach-Object FullName)
& "$bt\d8.bat" --min-api 33 --lib $jar --output "$out\dex" @classes
if ($LASTEXITCODE) { throw 'd8 failed' }

& "$bt\aapt2.exe" link -I $jar --manifest "$here\AndroidManifest.xml" -o "$out\unsigned.apk"
if ($LASTEXITCODE) { throw 'aapt2 failed' }

# add classes.dex at the zip root
Push-Location "$out\dex"; jar uf "$out\unsigned.apk" classes.dex; Pop-Location
if ($LASTEXITCODE) { throw 'adding dex failed' }

& "$bt\zipalign.exe" -f 4 "$out\unsigned.apk" "$out\aligned.apk"
if ($LASTEXITCODE) { throw 'zipalign failed' }

$ks = Join-Path $out 'debug.keystore'
# keytool prints progress on stderr; run it through cmd so PowerShell does not treat that as an error
cmd /c "keytool -genkeypair -keystore `"$ks`" -storepass android -keypass android -alias keytest -keyalg RSA -keysize 2048 -validity 3650 -dname CN=KeyTest >nul 2>&1"
if ($LASTEXITCODE) { throw 'keytool failed' }
& "$bt\apksigner.bat" sign --ks $ks --ks-pass pass:android --out "$out\keytest.apk" "$out\aligned.apk"
if ($LASTEXITCODE) { throw 'apksigner failed' }
Write-Host "Built $out\keytest.apk"
