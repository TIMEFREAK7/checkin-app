# Makes Check-in's Android signing key, once. Akuma runs it and types the password; Claude doesn't set key
# passwords. Everything lands in home\keys\checkin\ on the SSD (never in a repo):
#   checkin-release.jks              the key itself
#   keystore.properties              what scripts\build-apk.ps1 reads to sign release builds
#   fingerprint.txt, README.txt      the key's public ID, and how to use the key
#   checkin-keystore-backup.zip      all of these together: keep a copy somewhere safe outside the SSD
# Lose the key and the app can never be updated on a phone, only uninstalled and reinstalled (which loses
# the GitHub key and settings on that phone). Run it from the repo:
#   powershell -ExecutionPolicy Bypass -File scripts\make-keystore.ps1
$ErrorActionPreference = "Stop"
$ssd = (Resolve-Path (Join-Path $PSScriptRoot "..\..\..")).Path
$keys = Join-Path $ssd "home\keys\checkin"
$jks = Join-Path $keys "checkin-release.jks"
$props = Join-Path $keys "keystore.properties"
$fp = Join-Path $keys "fingerprint.txt"
$readme = Join-Path $keys "README.txt"
$zip = Join-Path $keys "checkin-keystore-backup.zip"
$keytool = Join-Path $ssd "tools\jdk21\bin\keytool.exe"

# Never overwrite a key: a new one can't update the app already on a phone.
if ((Test-Path $jks) -or (Test-Path $props)) {
  Write-Host "A Check-in key already exists in $keys. Nothing was changed." -ForegroundColor Yellow
  exit 1
}
if (-not (Test-Path $keytool)) { throw "keytool not found at $keytool (JDK 21 should be in tools\jdk21)." }

function Read-Plain([string]$prompt) {
  $secure = Read-Host $prompt -AsSecureString
  $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
  try { return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
}

Write-Host "Check-in signing key. Pick a password (at least 8 characters) and save it in your password manager."
Write-Host "Use plain letters, numbers and signs, but not = : \ or spaces (the settings file can't hold those cleanly)."
# Asks again on a slip, so one typo doesn't mean starting over.
while ($true) {
  $pw = Read-Plain "Password"
  if ($pw.Length -lt 8) { Write-Host "Too short: use at least 8 characters." -ForegroundColor Yellow; continue }
  if ($pw -match '[=:\\\s]' -or $pw -match '[^\x21-\x7e]') { Write-Host "Please leave out = : \ spaces and accented letters." -ForegroundColor Yellow; continue }
  if ((Read-Plain "Same password again") -cne $pw) { Write-Host "The two didn't match. Try again." -ForegroundColor Yellow; continue }
  break
}

New-Item -ItemType Directory -Force $keys | Out-Null
$env:CHECKIN_KS_PW = $pw # passed to keytool through the environment, so it never shows in a process list
$ErrorActionPreference = "Continue" # keytool writes normal messages to stderr
try {
  & $keytool -genkeypair -keystore $jks -storetype PKCS12 -alias checkin -keyalg RSA -keysize 2048 -validity 10000 `
    -storepass:env CHECKIN_KS_PW -keypass:env CHECKIN_KS_PW -dname "CN=Akuma, O=Check-in, C=IN" | Out-Null
  $made = $LASTEXITCODE -eq 0 -and (Test-Path $jks)
  $list = & $keytool -list -v -keystore $jks -storepass:env CHECKIN_KS_PW
} finally {
  Remove-Item Env:CHECKIN_KS_PW -ErrorAction SilentlyContinue
  $ErrorActionPreference = "Stop"
}
if (-not $made) { throw "keytool couldn't make the key." }

# PKCS12 keys use one password for the store and the key.
@(
  "# Check-in release signing (read by scripts\build-apk.ps1). Keep this folder off GitHub."
  "storeFile=checkin-release.jks"
  "storePassword=$pw"
  "keyAlias=checkin"
  "keyPassword=$pw"
) | Set-Content -LiteralPath $props -Encoding ASCII
$pw = $null

# The key's public ID: build-apk.ps1 refuses a build signed with any other key.
$sha = "$($list | Select-String 'SHA256:' | Select-Object -First 1)" -replace '.*SHA256:', '' -replace '[^0-9A-Fa-f]', ''
if ($sha.Length -ne 64) { throw "The key was made, but its fingerprint couldn't be read. Tell Claude before using it." }
$sha = $sha.ToLower()
Set-Content -LiteralPath $fp -Value $sha -Encoding ASCII

@(
  "Check-in signing key (com.timefreak7.checkin), made $(Get-Date -Format 'dd-MM-yyyy')"
  ""
  "checkin-release.jks   the key (PKCS12, alias: checkin)"
  "keystore.properties   the password in plain text, read by the build"
  "fingerprint.txt       the key's public ID (SHA-256): $sha"
  ""
  "To restore: unzip everything into home\keys\checkin\ on the SSD, then run"
  "github\checkin-app\scripts\build-apk.ps1"
  ""
  "Anyone with this zip can sign apps as Check-in. Keep it private, never on GitHub."
  "If every copy is lost, the app on the phone can't be updated, only uninstalled and reinstalled."
) | Set-Content -LiteralPath $readme -Encoding ASCII

Compress-Archive -LiteralPath $jks, $props, $fp, $readme -DestinationPath $zip -Force
Write-Host ""
Write-Host "Done. The key and its backup zip are in $keys" -ForegroundColor Green
Write-Host "You can go back to the chat. Claude builds the signed app next."
