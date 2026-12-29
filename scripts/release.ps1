# Local release helper: builds signed artifacts, writes release notes and
# publishes them to the GitHub repository's Releases tab using the gh CLI.
#
# Usage (from the repo root, after bumping versionName/versionCode):
#   pwsh scripts/release.ps1 -Tag v1.0.0
#
# Requires: gradlew (wrapper), a keystore.properties file (or it falls back
# to the debug keystore), and an authenticated `gh` CLI.

param(
    [Parameter(Mandatory = $true)]
    [string]$Tag,
    [string]$Remote = "origin"
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path $PSScriptRoot -Parent
Set-Location $repoRoot

Write-Host "==> Building signed release APK + AAB"
& .\gradlew.bat assembleRelease bundleRelease --no-daemon
if ($LASTEXITCODE -ne 0) { throw "Gradle build failed" }

$apk = Get-ChildItem app\build\outputs\apk\release\*.apk | Select-Object -First 1
$aab = Get-ChildItem app\build\outputs\bundle\release\*.aab | Select-Object -First 1
if (-not $apk -or -not $aab) { throw "Expected APK/AAB outputs not found" }

Write-Host "==> Generating release notes"
$ErrorActionPreference = "Continue"
$prev = git describe --tags --abbrev=0 "$Tag^" 2>$null
$ErrorActionPreference = "Stop"
if (-not $prev) { $prev = "" }
$notes = [System.Collections.Generic.List[string]]::new()
$notes.Add("## LEMON Manuals $Tag")
$notes.Add("")
$notes.Add("### Changes")
$notes.Add("")
if ($prev) {
    $log = git log --pretty=format:"- %s (%h)" "$prev..$Tag"
} else {
    $log = git log --pretty=format:"- %s (%h)" -20
}
$notes.AddRange([string[]]($log -split "`n"))
$notes.Add("")
$notes.Add("### Assets")
$notes.Add("- LEMON-Manuals-$Tag.apk - installable release APK (signed)")
$notes.Add("- LEMON-Manuals-$Tag.aab - Android App Bundle for Play Store uploads")
$notesFile = Join-Path $repoRoot "RELEASE_NOTES.md"
$notes | Set-Content -Path $notesFile -Encoding UTF8

Write-Host "==> Tagging and pushing"
$ErrorActionPreference = "Continue"
git tag $Tag 2>$null
git push $Remote $Tag 2>$null
git push $Remote main 2>$null
$ErrorActionPreference = "Stop"

Write-Host "==> Creating GitHub Release"
$apkName = "LEMON-Manuals-$Tag.apk"
$aabName = "LEMON-Manuals-$Tag.aab"
Copy-Item $apk.FullName (Join-Path $repoRoot $apkName)
Copy-Item $aab.FullName (Join-Path $repoRoot $aabName)

$ErrorActionPreference = "Continue"
$existing = gh release view $Tag 2>$null
if ($LASTEXITCODE -eq 0) {
    gh release edit $Tag --notes-file $notesFile
} else {
    gh release create $Tag --title "LEMON Manuals $Tag" --notes-file $notesFile
}
gh release upload $Tag $apkName $aabName --clobber
$ErrorActionPreference = "Stop"

Remove-Item $apkName, $aabName
Write-Host "Done: https://github.com/$(gh repo view --json nameWithOwner -q .nameWithOwner)/releases/tag/$Tag"