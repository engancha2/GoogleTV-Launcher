# Installs (or updates) TV Launcher on a TV over ADB, from the latest GitHub release:
#
#   tools\install-tv.ps1 -Ip 192.168.5.162
#
# ADB installs are not blocked by Play Protect's fraud protection (browser or USB installs are,
# because of the accessibility service). The TV needs "USB debugging" on, and the first time you
# have to accept "Allow debugging?" on its screen.
#
# Keep this file ASCII-only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.
param(
    [Parameter(Mandatory = $true)][string]$Ip,
    # Use a local APK instead of downloading the latest release.
    [string]$Apk = ""
)
$ErrorActionPreference = "Continue"
$adb = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"
if (-not (Test-Path $adb)) { $adb = "adb" }
$target = if ($Ip -match ':') { $Ip } else { "${Ip}:5555" }
$pkg = "com.mappscreen.tvlauncher"

if (-not $Apk) {
    $dir = Join-Path $env:TEMP "tvlauncher-release"
    New-Item -ItemType Directory -Force $dir | Out-Null
    Remove-Item (Join-Path $dir "*.apk") -ErrorAction SilentlyContinue
    gh release download -R engancha2/GoogleTV-Launcher -p "*.apk" -D $dir
    if ($LASTEXITCODE -ne 0) { throw "Could not download the latest release (is gh logged in?)" }
    $Apk = (Get-ChildItem (Join-Path $dir "*.apk") | Select-Object -First 1).FullName
}
Write-Host "APK: $Apk"

& $adb connect $target | Out-Host
for ($i = 0; $i -lt 40; $i++) {
    $state = (& $adb devices) | Select-String ([regex]::Escape($target)) | ForEach-Object { ($_ -split '\s+')[1] }
    if ($state -eq "device") { break }
    if ($i -eq 0) { Write-Host "Accept 'Allow debugging?' on the TV screen..." }
    Start-Sleep 3
}
if ($state -ne "device") { throw "The TV did not allow debugging ($state)" }

& $adb -s $target install -r $Apk
if ($LASTEXITCODE -ne 0) { throw "Install failed (a test build signed with another key must be uninstalled first)" }
# Let it update itself from GitHub Releases from now on.
& $adb -s $target shell appops set $pkg REQUEST_INSTALL_PACKAGES allow
$version = (& $adb -s $target shell dumpsys package $pkg) | Select-String "versionName" | Select-Object -First 1
Write-Host "Installed: $version"
& $adb -s $target shell am start -n "$pkg/.home.HomeActivity" | Out-Null
Write-Host "Done: TV Launcher is open on $target (the welcome wizard starts the first time)."
