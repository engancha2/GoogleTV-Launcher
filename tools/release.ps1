# Publishes a new version of TV Launcher (docs/UPDATES.md): raises the version, runs the tests,
# builds the signed APK, commits, tags, pushes and creates the GitHub Release the TVs update from.
#
#   tools\release.ps1 -Version 0.3.0 -Notes "What changes"
#
# Keep this file ASCII-only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.
param(
    [Parameter(Mandatory = $true)][string]$Version,
    [string]$Notes = "",
    # Optional last line of the version commit (e.g. a Co-Authored-By trailer).
    [string]$Trailer = ""
)
# git and gh print warnings on stderr: in Windows PowerShell that must not stop the script, so
# every native command is checked by its exit code instead.
$ErrorActionPreference = "Continue"
function Check([string]$what) {
    if ($LASTEXITCODE -ne 0) { throw "$what failed (exit code $LASTEXITCODE)" }
}
$root = Split-Path $PSScriptRoot -Parent
Set-Location $root

if ($Version -notmatch '^\d+\.\d+\.\d+$') { throw "Version must look like 1.2.3" }
if (-not (Test-Path "keystore.properties")) { throw "keystore.properties is missing (release signing key). See docs/UPDATES.md" }
if (git status --porcelain) { throw "There are uncommitted changes: commit them first" }
if (git tag --list "v$Version") { throw "Tag v$Version already exists" }

# 1. Version: versionCode always goes up.
$current = Get-Content "version.properties"
$code = [int](($current | Select-String '^versionCode=(\d+)').Matches[0].Groups[1].Value) + 1
$text = "# Raised by tools/release.ps1 on every release. versionCode must always go up.`nversionCode=$code`nversionName=$Version`n"
[System.IO.File]::WriteAllText((Join-Path $root "version.properties"), $text, (New-Object System.Text.UTF8Encoding $false))
Write-Host "Version $Version (code $code)"

# 2. Tests and signed build.
& .\gradlew.bat --console=plain --quiet :app:testDebugUnitTest :app:assembleRelease
if ($LASTEXITCODE -ne 0) {
    git checkout -- version.properties
    throw "Build or tests failed"
}
$apk = Join-Path $root "app\build\outputs\apk\release\TVLauncher-$Version.apk"
Copy-Item (Join-Path $root "app\build\outputs\apk\release\app-release.apk") $apk -Force
Write-Host "Built $apk"

# 3. Commit, tag, push.
git add version.properties; Check "git add"
if ($Trailer) { git commit -q -m "Version $Version" -m $Trailer } else { git commit -q -m "Version $Version" }
Check "git commit"
git tag -a "v$Version" -m "TV Launcher $Version"; Check "git tag"
git push -q origin HEAD; Check "git push"
git push -q origin "v$Version"; Check "git push tag"

# 4. GitHub Release with the APK: the TVs pick it up within a few hours.
if ($Notes) {
    gh release create "v$Version" $apk --title "TV Launcher $Version" --notes $Notes
} else {
    gh release create "v$Version" $apk --title "TV Launcher $Version" --generate-notes
}
Check "gh release create"
Write-Host "Published: TV Launcher $Version"
