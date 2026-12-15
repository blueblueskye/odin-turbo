# Quick check that the laptop tools work in a fresh shell.
"--- adb";  adb version
"--- java"; cmd /c "java -version 2>&1"
"--- ANDROID_HOME (this shell) = $env:ANDROID_HOME"
$saved = [Environment]::GetEnvironmentVariable('ANDROID_HOME', 'User')
"--- ANDROID_HOME (saved for user) = $saved"
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = $saved }
"--- SDK packages"
Get-ChildItem (Join-Path $env:ANDROID_HOME 'platforms'), (Join-Path $env:ANDROID_HOME 'build-tools') -Name
"--- licenses"
Get-ChildItem (Join-Path $env:ANDROID_HOME 'licenses') -Name -ErrorAction SilentlyContinue
