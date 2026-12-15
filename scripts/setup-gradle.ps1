# One-time: download Gradle (official services.gradle.org), verify SHA-256, extract it to
# downloads\ (used once to generate the wrapper) and seed the wrapper cache so the wrapper
# does not download the same zip a second time.
$ErrorActionPreference = 'Stop'
$Version = '9.9.4'
$Url     = "https://services.gradle.org/distributions/gradle-$Version-bin.zip"
$root    = Split-Path $PSScriptRoot
$dl      = Join-Path $root "downloads\gradle-$Version"
New-Item -ItemType Directory -Force $dl | Out-Null
$zip     = Join-Path $dl "gradle-$Version-bin.zip"

if (-not (Test-Path $zip)) {
    curl.exe -sSL --fail -o $zip $Url
    if ($LASTEXITCODE) { throw "download failed" }
}
$expected = (curl.exe -sL "$Url.sha256").Trim().ToLower()
$actual   = (Get-FileHash -Algorithm SHA256 $zip).Hash.ToLower()
if ($expected -ne $actual) { Remove-Item $zip; throw "SHA-256 mismatch ($actual vs $expected)" }
Write-Host "SHA-256 OK"

if (-not (Test-Path (Join-Path $dl "gradle-$Version\bin\gradle.bat"))) {
    Expand-Archive -Path $zip -DestinationPath $dl
}

# Seed ~/.gradle/wrapper/dists/gradle-X-bin/<base36(md5(url))>/ like Gradle's PathAssembler.
$md5   = [System.Security.Cryptography.MD5]::Create().ComputeHash([Text.Encoding]::UTF8.GetBytes($Url))
# BigInteger wants little-endian bytes; a trailing 0 byte keeps it positive.
$le    = [byte[]]$md5.Clone(); [Array]::Reverse($le)
$n     = [System.Numerics.BigInteger]::new([byte[]]($le + [byte]0))
$chars = '0123456789abcdefghijklmnopqrstuvwxyz'; $s = ''
$big36 = [System.Numerics.BigInteger]36
while ($n.Sign -gt 0) {
    $r = [int][System.Numerics.BigInteger]::Remainder($n, $big36)
    $s = $chars[$r] + $s
    $n = [System.Numerics.BigInteger]::Divide($n, $big36)
}
if (-not $s) { throw "hash calculation failed" }
$distDir = Join-Path $env:USERPROFILE ".gradle\wrapper\dists\gradle-$Version-bin\$s"
New-Item -ItemType Directory -Force $distDir | Out-Null
if (-not (Test-Path (Join-Path $distDir "gradle-$Version-bin.zip"))) { Copy-Item $zip $distDir }
Write-Host "Wrapper cache seeded: $distDir"
Write-Host "SETUP-GRADLE DONE"
