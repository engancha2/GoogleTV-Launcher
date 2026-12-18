# Renders the Google Play store graphics from graphics.html into docs/play/ with Edge (headless).
#
#   tools\play-graphics\render.ps1
#
# Keep this file ASCII-only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.
$ErrorActionPreference = "Continue"
$edge = @(
    "${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe",
    "$env:ProgramFiles\Microsoft\Edge\Application\msedge.exe"
) | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $edge) { throw "Microsoft Edge not found" }

$root = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$out = Join-Path $root "docs\play"
New-Item -ItemType Directory -Force $out | Out-Null
$page = (New-Object System.Uri (Join-Path $PSScriptRoot "graphics.html")).AbsoluteUri
$profile = Join-Path $env:TEMP "tvlauncher-edge-render"

$jobs = @(
    @{ Hash = "icon";       File = "icon-512.png";          W = 512;  H = 512 },
    @{ Hash = "feature-es"; File = "feature-es-1024x500.png"; W = 1024; H = 500 },
    @{ Hash = "feature-en"; File = "feature-en-1024x500.png"; W = 1024; H = 500 },
    @{ Hash = "banner";     File = "tv-banner-1280x720.png"; W = 1280; H = 720 }
)
foreach ($j in $jobs) {
    $file = Join-Path $out $j.File
    & $edge --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=1 `
        "--user-data-dir=$profile" "--window-size=$($j.W),$($j.H)" "--screenshot=$file" `
        "$page#$($j.Hash)" 2>$null | Out-Null
    if (Test-Path $file) { Write-Host "OK  $file" } else { Write-Host "FAILED  $($j.File)" }
}
