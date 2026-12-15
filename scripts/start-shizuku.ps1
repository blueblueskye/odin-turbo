# Start the Shizuku server on the Odin 3 (needed after every reboot).
# 1) connect (USB or Wi-Fi)  2) skip if shizuku_server already runs (unless -Force)
# 3) run libshizuku.so from Shizuku's install folder (path changes when Shizuku updates,
#    so it is read from `pm path`), falling back to the older start.sh method.
param([switch]$Force)
$ErrorActionPreference = 'Stop'
$Pkg = 'moe.shizuku.privileged.api'

$serial = & (Join-Path $PSScriptRoot 'connect.ps1')
if ($LASTEXITCODE -ne 0 -or -not $serial) { exit 1 }
$serial = @($serial)[-1]

function Get-ServerPid {
    (adb -s $serial shell "pidof shizuku_server" 2>$null | Out-String).Trim()
}

if (-not $Force) {
    $running = Get-ServerPid
    if ($running) { Write-Host "Shizuku is already running (pid $running)."; exit 0 }
}

$apkLine = (adb -s $serial shell pm path $Pkg 2>$null | Select-Object -First 1)
if (-not $apkLine) {
    Write-Error "Shizuku is not installed on the device ($Pkg)."
    exit 1
}
$apkPath = ($apkLine -replace '^package:', '').Trim()
$lib = ($apkPath -replace '/base\.apk$', '') + '/lib/arm64/libshizuku.so'

$hasLib = (adb -s $serial shell "[ -f '$lib' ] && echo yes" 2>$null | Out-String).Trim()
if ($hasLib -eq 'yes') {
    Write-Host "Starting Shizuku: $lib"
    adb -s $serial shell $lib
} else {
    $sh = '/sdcard/Android/data/moe.shizuku.privileged.api/start.sh'
    Write-Host "libshizuku.so not found, trying $sh"
    adb -s $serial shell sh $sh
}

Start-Sleep -Seconds 2
$serverPid = Get-ServerPid
if ($serverPid) {
    Write-Host "Shizuku is running (pid $serverPid)."
    exit 0
}
Write-Error "Shizuku did not start. Open the Shizuku app on the Odin and check 'View command'."
exit 1
