# Installs a debug build with every chapter open on an emulator, leaving the sources as they were.
param(
    # Emulator to start when none is running. Defaults to the first one listed.
    [string]$Avd
)

$root = (Resolve-Path (Join-Path $PSScriptRoot '..\..\..')).Path
Set-Location $root

$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$line = Get-Content local.properties -ErrorAction SilentlyContinue | Where-Object { $_ -like 'sdk.dir=*' }
if ($line) { $sdk = $line.Substring(8) -replace '\\:', ':' -replace '\\\\', '\' }
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$emulator = Join-Path $sdk 'emulator\emulator.exe'

# Only ever an emulator: a phone that is plugged in must not get this build.
function Get-Emulator {
    & $adb devices | ForEach-Object { if ($_ -match '^(emulator-\d+)\s+device$') { $Matches[1] } } |
        Select-Object -First 1
}

$serial = Get-Emulator
if (-not $serial) {
    if (-not $Avd) { $Avd = & $emulator -list-avds | Where-Object { $_ -notmatch '\s' } | Select-Object -First 1 }
    if (-not $Avd) { throw 'No emulator is running and no virtual device exists.' }
    "Starting emulator $Avd"
    Start-Process $emulator -ArgumentList '-avd', $Avd
}

$deadline = (Get-Date).AddMinutes(4)
while (-not ($serial -and "$(& $adb -s $serial shell getprop sys.boot_completed)".Trim() -eq '1')) {
    if ((Get-Date) -gt $deadline) { throw 'The emulator did not finish booting in 4 minutes.' }
    Start-Sleep 3
    $serial = Get-Emulator
}

$file = Join-Path $root 'core\content\src\main\kotlin\codehax\content\RelayMap.kt'
$original = [IO.File]::ReadAllBytes($file)
$text = [IO.File]::ReadAllText($file)
$changed = $text
$locks = @{
    'open = open && chapter.missing == 0' = 'open = true // TEMPORARY unlocked build'
    'val passed = chapters.any { it.id == track.after && it.open && it.missing == 0 }' = 'val passed = true // TEMPORARY unlocked build'
    'val passed = act.isNotEmpty() && act.all { it.open && it.missing == 0 }' = 'val passed = true // TEMPORARY unlocked build'
}
$found = $true
foreach ($lock in $locks.Keys) {
    if (-not $changed.Contains($lock)) { $found = $false }
    $changed = $changed.Replace($lock, $locks[$lock])
}
if (-not $found) {
    throw "The line that locks chapters is not in $file. It changed, or an earlier run left it patched."
}

$previousSerial = $env:ANDROID_SERIAL
try {
    [IO.File]::WriteAllText($file, $changed)
    $env:ANDROID_SERIAL = $serial
    .\gradlew.bat :app:installDebug --console=plain -q
    $exit = $LASTEXITCODE
} finally {
    [IO.File]::WriteAllBytes($file, $original)
    $env:ANDROID_SERIAL = $previousSerial
}
if ($exit -ne 0) { throw "Gradle failed with exit code $exit; nothing was installed." }

& $adb -s $serial shell am force-stop com.sebastianortiz.codehax
& $adb -s $serial shell am start -n com.sebastianortiz.codehax/codehax.app.MainActivity | Out-Null
"Unlocked build installed and opened on $serial."
