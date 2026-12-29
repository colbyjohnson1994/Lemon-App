# Creates (or reuses) the keystore used to sign release builds.
#
# Usage (from the repo root):
#   pwsh scripts/create-keystore.ps1 [-KeyAlias lemon-release]
#
# It writes keystore.properties (git-ignored) and prints the values you need
# to add as GitHub secrets for the release workflow:
#   ANDROID_SIGNING_KEYSTORE_BASE64  ->  base64 of the .jks file
#   ANDROID_SIGNING_STORE_PASSWORD
#   ANDROID_SIGNING_KEY_ALIAS
#   ANDROID_SIGNING_KEY_PASSWORD

param(
    [string]$KeyAlias = "lemon-release",
    [string]$StorePassword = "",
    [string]$KeyPassword = "",
    [int]$ValidityDays = 10000,
)

$ErrorActionPreference = "Stop"

$repoRoot = Split-Path $PSScriptRoot -Parent
$jksPath = Join-Path $repoRoot "signing-release.jks"

if (-not $StorePassword) { $StorePassword = -join ((48..57) + (65..90) + (97..122) | Get-Random -Count 24 | ForEach-Object { [char]$_ }) }
if (-not $KeyPassword) { $KeyPassword = $StorePassword }

if (Test-Path $jksPath) {
    Write-Host "Keystore already exists at $jksPath — reusing it."
} else {
    Write-Host "Generating new keystore at $jksPath ..."
    keytool -genkeypair -v `
        -keystore $jksPath `
        -alias $KeyAlias `
        -keyalg RSA -keysize 2048 `
        -validity $ValidityDays `
        -storepass $StorePassword `
        -keypass $KeyPassword `
        -dname "CN=LEMON Manuals, OU=Mobile, O=LEMON, L=Internet, C=US"
}

# Write keystore.properties for local Gradle builds.
$propsPath = Join-Path $repoRoot "keystore.properties"
@"
storeFile=signing-release.jks
storePassword=$StorePassword
keyAlias=$KeyAlias
keyPassword=$KeyPassword
"@ | Set-Content -Path $propsPath -Encoding UTF8

Write-Host ""
Write-Host "keystore.properties written to $propsPath"
Write-Host ""
Write-Host "For GitHub Actions, add these repository secrets:"
$b64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes($jksPath))
Write-Host "  ANDROID_SIGNING_KEYSTORE_BASE64 = (run: Get-Content $jksPath -AsByteStream | ForEach-Object { [Convert]::ToBase64String([Convert]::ToBase64String($_)) } — or simply: base64 $jksPath)"
Write-Host "  ANDROID_SIGNING_STORE_PASSWORD  = $StorePassword"
Write-Host "  ANDROID_SIGNING_KEY_ALIAS       = $KeyAlias"
Write-Host "  ANDROID_SIGNING_KEY_PASSWORD    = $KeyPassword"
Write-Host ""
Write-Host "Note: keep the .jks and these passwords safe. Losing them means"
Write-Host "you cannot publish updates to the same listing."