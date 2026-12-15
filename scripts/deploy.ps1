# Build, install and start Odin Turbo on the Odin 3 in one go:
# connect -> build -> install -> grants (overlay, accessibility, Shizuku) -> launch.
#   .\scripts\deploy.ps1            normal
#   .\scripts\deploy.ps1 -NoBuild   install the last built APK
param([switch]$NoBuild)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot
$Pkg  = 'dev.ray.odinturbo'
$A11y = "$Pkg/$Pkg.service.TurboAccessibilityService"
$Apk  = Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'

# 1) connect
$serial = @(& (Join-Path $PSScriptRoot 'connect.ps1'))[-1]
if ($LASTEXITCODE -ne 0 -or -not $serial) { exit 1 }
function Invoke-Adb { & adb -s $serial @args }

# 2) build
if (-not $NoBuild) {
    if (-not $env:JAVA_HOME) { $env:JAVA_HOME = [Environment]::GetEnvironmentVariable('JAVA_HOME', 'Machine') }
    Push-Location $root
    try {
        cmd /c ".\gradlew.bat assembleDebug --console=plain -q"
        if ($LASTEXITCODE -ne 0) { throw "Gradle build failed" }
    } finally { Pop-Location }
}

# 3) install
Write-Host "Installing $Apk"
Invoke-Adb install -r $Apk
if ($LASTEXITCODE -ne 0) { throw "adb install failed" }

# 4) grants
Invoke-Adb shell appops set $Pkg SYSTEM_ALERT_WINDOW allow
$current = ((Invoke-Adb shell settings get secure enabled_accessibility_services) | Out-String).Trim()
$items = @($current -split ':' | Where-Object { $_ -and $_ -ne 'null' })
if ($items -notcontains $A11y) {
    $items += $A11y
    Invoke-Adb shell settings put secure enabled_accessibility_services ("'" + ($items -join ':') + "'")
}
Invoke-Adb shell settings put secure accessibility_enabled 1
Write-Host "Accessibility services: $((Invoke-Adb shell settings get secure enabled_accessibility_services) | Out-String)".Trim()

# Shizuku (skips if already running)
& (Join-Path $PSScriptRoot 'start-shizuku.ps1') | Out-Host

# 5) launch
Invoke-Adb shell am start -n "$Pkg/.MainActivity" | Out-Host
Write-Host "DEPLOY DONE"
