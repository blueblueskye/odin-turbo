# Connect adb to the Odin 3: USB cable if plugged in, otherwise Wi-Fi.
# The wireless-debugging port changes after a reboot or Wi-Fi reconnect, so if the
# saved address fails we look the device up with `adb mdns services` and save the new one.
#
# Usage:  .\scripts\connect.ps1            (prints the serial on success)
#         $serial = & .\scripts\connect.ps1  (from other scripts)
$ErrorActionPreference = 'Stop'

$AddressFile = Join-Path $PSScriptRoot 'device.txt'   # last known ip:port

function Test-Device([string]$serial) {
    $state = (adb -s $serial get-state 2>$null)
    return ($LASTEXITCODE -eq 0 -and $state -eq 'device')
}

function Connect-Address([string]$addr) {
    $out = (adb connect $addr 2>&1) -join ' '
    Write-Host "adb connect $addr -> $out"
    return (($out -match 'connected to') -and (Test-Device $addr))
}

# 0) USB cable: prefer it when an Odin 3 is plugged in (USB debugging must be on).
$usb = adb devices 2>$null |
    Where-Object { $_ -match '^(\S+)\s+device$' } |
    ForEach-Object { ($_ -split '\s+')[0] } |
    Where-Object { $_ -notmatch ':' -and $_ -notmatch '_adb-tls-' } |
    Where-Object { (adb -s $_ shell getprop ro.product.model 2>$null) -eq 'Odin3' } |
    Select-Object -First 1
if ($usb) {
    Write-Host "Using USB: $usb"
    Write-Output $usb
    exit 0
}

# 1) Saved Wi-Fi address
$saved = if (Test-Path $AddressFile) { (Get-Content $AddressFile -Raw).Trim() } else { '' }
if ($saved -and (Connect-Address $saved)) {
    Write-Output $saved
    exit 0
}

# 2) Find the current port through mDNS
Write-Host "Saved address failed; looking for the Odin with adb mdns services..."
$found = $null
for ($i = 0; $i -lt 5 -and -not $found; $i++) {
    $addresses = @(adb mdns services 2>$null |
        Where-Object { $_ -match '_adb-tls-connect' -and $_ -match '(\d{1,3}(\.\d{1,3}){3}:\d+)' } |
        ForEach-Object { [regex]::Match($_, '\d{1,3}(\.\d{1,3}){3}:\d+').Value })
    foreach ($a in $addresses) {
        # Other Android devices may answer too: only accept an Odin 3.
        if ((Connect-Address $a) -and (adb -s $a shell getprop ro.product.model 2>$null) -eq 'Odin3') { $found = $a; break }
    }
    if (-not $found) { Start-Sleep -Seconds 2 }
}

if (-not $found) {
    Write-Error ("Odin not found. On the Odin: Settings > System > Developer options > " +
                 "turn Wireless debugging ON (same Wi-Fi as the PC), then run this again. " +
                 "First time: pair with `adb pair <ip:port>`, or use a USB cable.")
    exit 1
}

Set-Content -Path $AddressFile -Value $found -Encoding ascii
Write-Host "Saved new address $found"
Write-Output $found
exit 0
