# Copy the speech language packs from the laptop to Amber Companion on the phone over USB (owner choice 2026-11-30).
# Needs: the phone plugged in with USB debugging on, Amber Companion installed (debug build), adb on PATH.
# Afterwards open Companion > Settings > Speech languages and tap "Check files" on each pack.
# Usage:  .\push-packs.ps1                 (all packs)
#         .\push-packs.ps1 lang-te lang-eu (only these)
param([string[]]$Packs)
$ErrorActionPreference = "Continue"   # adb writes progress to stderr; PowerShell 5.1 would treat that as an error
function Invoke-Adb { $out = & adb @args 2>&1; if ($LASTEXITCODE -ne 0) { throw "adb $($args -join ' ') failed: $out" }; $out }
$pkg  = "com.nunna.embercompanion"
$root = Join-Path $env:LOCALAPPDATA "nunna\models\phone"
if (-not $Packs) { $Packs = Get-ChildItem $root -Directory -Filter "lang-*" | ForEach-Object Name }
$dev = (adb devices | Select-String "\tdevice$")
if (-not $dev) { throw "No phone found. Plug it in and allow USB debugging." }
foreach ($p in $Packs) {
    $src = Join-Path $root $p
    if (-not (Test-Path (Join-Path $src "MANIFEST.sha256"))) { throw "$p has no MANIFEST.sha256 - run make_manifests.py first." }
    $tmp = "/data/local/tmp/amber-packs/$p"
    Write-Output "== $p : copying to the phone"
    adb shell "rm -rf $tmp; mkdir -p $tmp" | Out-Null
    Get-ChildItem $src -File | Where-Object Name -ne ".verified" | ForEach-Object { Invoke-Adb push $_.FullName "$tmp/$($_.Name)" | Out-Null; Write-Output "   $($_.Name)" }
    adb shell "chmod -R a+rX /data/local/tmp/amber-packs" | Out-Null
    Write-Output "== $p : moving into Amber Companion"
    Invoke-Adb shell "run-as $pkg sh -c 'rm -rf files/models/$p; mkdir -p files/models/$p && cp $tmp/* files/models/$p/'" | Out-Null
    adb shell "rm -rf $tmp" | Out-Null
    $n = adb shell "run-as $pkg ls files/models/$p" | Measure-Object -Line
    Write-Output "   $($n.Lines) files in place"
}
adb shell "rm -rf /data/local/tmp/amber-packs" | Out-Null
Write-Output "Done. On the phone: Companion > Settings > Speech languages > Check files."
