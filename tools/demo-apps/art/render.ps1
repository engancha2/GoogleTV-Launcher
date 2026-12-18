# Renders the demo apps' banners and icons (demo-art.html) into each app's resources with Edge.
#
#   tools\demo-apps\art\render.ps1
#
# Keep this file ASCII-only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.
$ErrorActionPreference = "Continue"
$edge = @(
    "${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe",
    "$env:ProgramFiles\Microsoft\Edge\Application\msedge.exe"
) | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $edge) { throw "Microsoft Edge not found" }

$src = Join-Path (Split-Path $PSScriptRoot -Parent) "app\src"
$page = (New-Object System.Uri (Join-Path $PSScriptRoot "demo-art.html")).AbsoluteUri
$profile = Join-Path $env:TEMP "tvlauncher-edge-render"
# App name -> has a TV banner (the apps without one show their icon, like phone apps).
$apps = [ordered]@{
    cinemax = $true; serieland = $true; kidstv = $true; deportes = $true; ritmo = $true; podcasts = $false
    galaxyrace = $true; puzzlebox = $true; noticias = $false; fotos = $false; tiempo = $false; navegador = $true
}

function Render([string]$hash, [string]$file, [int]$w, [int]$h) {
    New-Item -ItemType Directory -Force (Split-Path $file -Parent) | Out-Null
    & $edge --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=1 `
        --default-background-color=00000000 "--user-data-dir=$profile" "--window-size=$w,$h" `
        "--screenshot=$file" "$page#$hash" 2>$null | Out-Null
    if (Test-Path $file) { Write-Host "OK  $file" } else { Write-Host "FAILED  $hash" }
}

foreach ($app in $apps.Keys) {
    Render "icon-$app" (Join-Path $src "$app\res\drawable-xxxhdpi\icon.png") 192 192
    if ($apps[$app]) { Render "banner-$app" (Join-Path $src "$app\res\drawable-xxhdpi\banner.png") 960 540 }
}
