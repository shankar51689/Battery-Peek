# Makes the signed .aab for the Play Store.
#
# First run:  asks for your details and a password, then makes battery-peek.jks and keystore.properties.
# Later runs: picks both up from this folder and asks nothing.
#
# The password is typed here only. It is stored in keystore.properties, which git ignores.

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$propertiesFile = Join-Path $root 'keystore.properties'
$bundle = Join-Path $root 'app\build\outputs\bundle\release\app-release.aab'

function Stop-Release([string]$message) {
    Write-Host ''
    Write-Host "STOPPED: $message" -ForegroundColor Red
    exit 1
}

function Find-JavaTool([string]$name) {
    if ($env:JAVA_HOME) {
        $tool = Join-Path $env:JAVA_HOME "bin\$name.exe"
        if (Test-Path -LiteralPath $tool) { return $tool }
    }
    $command = Get-Command "$name.exe" -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($command) { return $command.Source }
    Stop-Release "$name was not found. Install JDK 17 or set JAVA_HOME."
}

# Runs a Java tool. Its messages on the error stream must not stop the script; the exit code decides.
function Invoke-Tool([string]$tool, [string[]]$arguments) {
    $ErrorActionPreference = 'Continue'
    $script:toolOutput = & $tool @arguments 2>&1 | ForEach-Object { "$_" }
    return $LASTEXITCODE
}

function Read-Detail([string]$question, [string]$pattern, [string]$hint, [switch]$Optional) {
    while ($true) {
        $answer = "$(Read-Host $question)".Trim()
        if (-not $answer -and $Optional) { return '' }
        if ($answer -cmatch $pattern) { return $answer }
        Write-Host "  $hint" -ForegroundColor Yellow
    }
}

function Read-Password([string]$question) {
    $secure = Read-Host $question -AsSecureString
    return (New-Object System.Net.NetworkCredential('', $secure)).Password
}

function Save-Properties([string]$store, [string]$alias, [string]$password) {
    $escaped = $password.Replace('\', '\\')
    $lines = @(
        '# Private. Do not share this file.',
        "storeFile=$store",
        "storePassword=$escaped",
        "keyAlias=$alias",
        "keyPassword=$escaped"
    )
    # Plain ASCII: Gradle would read a byte order mark as part of the first line.
    [IO.File]::WriteAllText($propertiesFile, ($lines -join "`n") + "`n", [Text.Encoding]::ASCII)
}

function New-Key([string]$keytool) {
    $text = '^[A-Za-z0-9][A-Za-z0-9 .&''-]*$'
    $hint = 'Use English letters, numbers and spaces.'
    Write-Host ''
    Write-Host 'No signing key yet, so let us make one. This happens only once.' -ForegroundColor Cyan
    Write-Host 'Your name, city and the rest can be seen by anyone inside the published app.'
    Write-Host ''
    $name = Read-Detail 'Your name or developer name' $text $hint
    $organisation = Read-Detail 'Organisation (Enter to skip)' $text $hint -Optional
    $city = Read-Detail 'City' $text $hint
    $state = Read-Detail 'State' $text $hint
    $country = (Read-Detail 'Country code, for example IN' '^[A-Za-z]{2}$' 'Two letters, for example IN.').ToUpperInvariant()
    while ($true) {
        $password = Read-Password 'New password (hidden while you type)'
        if ($password -cnotmatch '^[\x21-\x7E]{8,}$') {
            Write-Host '  At least 8 letters, numbers or signs, without spaces.' -ForegroundColor Yellow
            continue
        }
        if ((Read-Password 'Same password again') -ceq $password) { break }
        Write-Host '  The two passwords are different. Try again.' -ForegroundColor Yellow
    }
    $parts = @("CN=$name")
    if ($organisation) { $parts += "O=$organisation" }
    $parts += "L=$city", "ST=$state", "C=$country"

    $env:BATTERY_PEEK_KEY = $password
    try {
        $code = Invoke-Tool $keytool @(
            '-genkeypair', '-keystore', (Join-Path $root 'battery-peek.jks'), '-storetype', 'PKCS12', '-alias', 'upload',
            '-keyalg', 'RSA', '-keysize', '2048', '-validity', '10000',
            '-storepass:env', 'BATTERY_PEEK_KEY', '-dname', ($parts -join ', '))
    } finally {
        Remove-Item Env:BATTERY_PEEK_KEY
    }
    if ($code -ne 0) { Stop-Release "The key could not be made. $($toolOutput -join ' ')" }
    Save-Properties 'battery-peek.jks' 'upload' $password
    Write-Host ''
    Write-Host 'Made battery-peek.jks and keystore.properties.' -ForegroundColor Green
    Write-Host 'Keep a copy of both somewhere safe, outside this computer.' -ForegroundColor Yellow
}

# For a .jks that is already in the folder, for example one made with Android Studio.
function Use-ExistingKey([string]$keytool, [IO.FileInfo]$store) {
    Write-Host ''
    Write-Host "Found $($store.Name). It will be used for signing." -ForegroundColor Cyan
    $alias = Read-Detail 'Key alias (the one made by this script is: upload)' '^[A-Za-z0-9 ._-]+$' 'Type the alias of the key.'
    $password = Read-Password 'Password of the .jks file'
    if ($password -cnotmatch '^[\x21-\x7E]+$') { Stop-Release 'This script needs a password without spaces. Fill in keystore.properties by hand instead.' }
    $env:BATTERY_PEEK_KEY = $password
    try {
        $code = Invoke-Tool $keytool @('-list', '-keystore', $store.FullName, '-alias', $alias, '-storepass:env', 'BATTERY_PEEK_KEY')
    } finally {
        Remove-Item Env:BATTERY_PEEK_KEY
    }
    if ($code -ne 0) { Stop-Release 'The password or the alias is wrong. Nothing was changed.' }
    Save-Properties $store.Name $alias $password
    Write-Host 'Made keystore.properties.' -ForegroundColor Green
}

$keytool = Find-JavaTool 'keytool'
$jarsigner = Find-JavaTool 'jarsigner'

if (-not (Test-Path -LiteralPath $propertiesFile)) {
    $stores = @(Get-ChildItem -LiteralPath $root -File | Where-Object { $_.Extension -in '.jks', '.keystore' })
    if ($stores.Count -gt 1) { Stop-Release 'There is more than one key file here. Keep only the one for this app.' }
    if ($stores.Count -eq 1) { Use-ExistingKey $keytool $stores[0] } else { New-Key $keytool }
}

Write-Host ''
Write-Host 'Running the tests and making the signed file. This can take a few minutes.' -ForegroundColor Cyan
Push-Location $root
try {
    & (Join-Path $root 'gradlew.bat') ':app:testDebugUnitTest' ':app:lintRelease' ':app:bundleRelease' '--console=plain' '-q' | Out-Host
    $code = $LASTEXITCODE
} finally {
    Pop-Location
}
if ($code -ne 0) { Stop-Release 'The build failed. The reason is written above.' }

$code = Invoke-Tool $jarsigner @('-verify', $bundle)
if ($code -ne 0 -or -not ($toolOutput -match '^jar verified')) { Stop-Release 'The file was built but it is not signed. Check keystore.properties.' }

$gradle = Get-Content -Raw -LiteralPath (Join-Path $root 'app\build.gradle.kts')
$versionCode = [regex]::Match($gradle, 'versionCode = (\d+)').Groups[1].Value
$versionName = [regex]::Match($gradle, 'versionName = "([^"]+)"').Groups[1].Value
$folder = Join-Path $root 'play-store\upload'
New-Item -ItemType Directory -Force $folder | Out-Null
$result = Join-Path $folder "battery-peek-$versionName-$versionCode.aab"
Copy-Item -LiteralPath $bundle -Destination $result -Force

Write-Host ''
Write-Host 'Done. Upload this file in Play Console:' -ForegroundColor Green
Write-Host "  $result"
Write-Host "Version $versionName, number $versionCode. Raise versionCode in app\build.gradle.kts before the next upload."
