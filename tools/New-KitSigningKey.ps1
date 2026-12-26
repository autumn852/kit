# Creates Kit's release signing key and stores it as GitHub Actions secrets on autumn852/kit.
# Run once in PowerShell on your own computer. The key never goes into the repo.
$ErrorActionPreference = "Stop"
$repo = "autumn852/kit"
$dir = Join-Path $env:USERPROFILE "kit-signing"
New-Item -ItemType Directory -Force -Path $dir | Out-Null
$ks = Join-Path $dir "kit-release.keystore"
if (Test-Path $ks) { throw "A key already exists at $ks. Delete that folder first only if you really want a new key." }

# Find keytool: PATH, JAVA_HOME, or Android Studio's bundled JDK.
$keytool = (Get-Command keytool -ErrorAction SilentlyContinue).Source
if (-not $keytool -and $env:JAVA_HOME) {
    $c = Join-Path $env:JAVA_HOME "bin\keytool.exe"
    if (Test-Path $c) { $keytool = $c }
}
if (-not $keytool) {
    foreach ($c in @("$env:ProgramFiles\Android\Android Studio\jbr\bin\keytool.exe",
                     "$env:LOCALAPPDATA\Programs\Android Studio\jbr\bin\keytool.exe")) {
        if (Test-Path $c) { $keytool = $c; break }
    }
}
if (-not $keytool) { throw "keytool not found. Install a JDK with: winget install EclipseAdoptium.Temurin.17.JDK   then open a new PowerShell and run this again." }

# 32-character random password from the system's secure random generator.
$chars = [char[]]'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'
$bytes = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$pw = -join ($bytes | ForEach-Object { $chars[$_ % $chars.Length] })

& $keytool -genkeypair -keystore $ks -storetype PKCS12 -alias kit -keyalg RSA -keysize 4096 -validity 10000 -storepass $pw -keypass $pw -dname "CN=Kit"
if ($LASTEXITCODE -ne 0) { throw "keytool failed." }
$b64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes($ks))
Set-Content -Path (Join-Path $dir "password.txt") -Value $pw -NoNewline

if (Get-Command gh -ErrorAction SilentlyContinue) {
    gh secret set KIT_KEYSTORE_BASE64 --repo $repo --body $b64
    gh secret set KIT_KEYSTORE_PASSWORD --repo $repo --body $pw
    gh secret set KIT_KEY_PASSWORD --repo $repo --body $pw
    if ($LASTEXITCODE -ne 0) { throw "gh couldn't set the secrets. Run 'gh auth login' and try again (delete $dir first)." }
    Write-Host ""
    Write-Host "Done. The three secrets are set on $repo." -ForegroundColor Green
} else {
    Set-Content -Path (Join-Path $dir "KIT_KEYSTORE_BASE64.txt") -Value $b64 -NoNewline
    Write-Host ""
    Write-Host "gh isn't installed, so add three secrets by hand at:" -ForegroundColor Yellow
    Write-Host "  https://github.com/$repo/settings/secrets/actions/new"
    Write-Host "  KIT_KEYSTORE_BASE64   = contents of $dir\KIT_KEYSTORE_BASE64.txt"
    Write-Host "  KIT_KEYSTORE_PASSWORD = contents of $dir\password.txt"
    Write-Host "  KIT_KEY_PASSWORD      = contents of $dir\password.txt"
}
Write-Host ""
Write-Host "Back up the folder $dir somewhere private (a password manager or private drive)."
Write-Host "Without it, a future key change means one uninstall and reinstall of Kit."
