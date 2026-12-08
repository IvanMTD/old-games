# Собирает OldGamesSetup-<версия>.exe.
#   powershell -File installer/build-installer.ps1
#   powershell -File installer/build-installer.ps1 -SkipAppImage   # только пересобрать .exe
#
# Нужны JDK 17+ (jpackage) и Inno Setup 6+ (ISCC.exe). Inno Setup ставится, например,
#   winget install JRSoftware.InnoSetup
[CmdletBinding()]
param(
    [string]$Version = '0.1.0-alpha',
    [string]$InnoSetupHome = $env:INNO_SETUP_HOME,
    [switch]$SkipAppImage
)

$ErrorActionPreference = 'Stop'

$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$buildDir = Join-Path $root 'build\installer'
$appDest = Join-Path $buildDir 'app-image'
$appRoot = Join-Path $appDest 'Old Games'
$setupOut = Join-Path $buildDir 'setup'
$libDir = Join-Path $root 'desktop\build\install\desktop\lib'
$issPath = Join-Path $root 'installer\old-games.iss'

$numericParts = (($Version -split '-')[0]).Split('.')
while ($numericParts.Count -lt 4) { $numericParts += '0' }
$numericVersion = ($numericParts[0..3] -join '.')
$jpackageVersion = ($numericParts[0..2] -join '.')

if (-not $SkipAppImage) {
    $java = (Get-Command java -ErrorAction SilentlyContinue).Source
    if (-not $java) { throw 'Не найден java. Нужен JDK 17+ в PATH.' }
    $jpackage = Join-Path (Split-Path $java -Parent) 'jpackage.exe'
    if (-not (Test-Path $jpackage)) { throw "Не найден jpackage: $jpackage" }

    Push-Location $root
    try {
        & .\gradlew.bat :desktop:installDist --console=plain
        if ($LASTEXITCODE -ne 0) { throw 'Сборка :desktop:installDist завершилась с ошибкой.' }
    } finally {
        Pop-Location
    }

    Remove-Item $appDest -Recurse -Force -ErrorAction SilentlyContinue
    New-Item -ItemType Directory -Force -Path $appDest | Out-Null

    & $jpackage `
        --type app-image `
        --name 'Old Games' `
        --app-version $jpackageVersion `
        --input $libDir `
        --main-jar 'desktop-0.1.0.jar' `
        --main-class 'ru.morgan.oldgames.desktop.DesktopLauncher' `
        --dest $appDest `
        --icon (Join-Path $root 'installer\branding\old-games.ico') `
        --vendor 'Old Games' `
        --description 'Сборник классических аркад в средневековом стиле' `
        --java-options '-Dfile.encoding=UTF-8' `
        --java-options '-Dsun.stdout.encoding=UTF-8' `
        --java-options '-Dsun.stderr.encoding=UTF-8'
    if ($LASTEXITCODE -ne 0) { throw 'jpackage завершился с ошибкой.' }

    # Игра ищет assets рядом с собой; jpackage копирует только app/ и runtime/.
    Copy-Item -Path (Join-Path $root 'assets') -Destination $appRoot -Recurse -Force
} elseif (-not (Test-Path (Join-Path $appRoot 'Old Games.exe'))) {
    throw "Нет готового app-image: $appRoot. Запустите без -SkipAppImage."
}

# Inno Setup 6: ISCC.exe.
$isccCandidates = @()
if ($InnoSetupHome) { $isccCandidates += (Join-Path $InnoSetupHome 'ISCC.exe') }
$isccCandidates += @(
    (Join-Path $env:LOCALAPPDATA 'Programs\Inno Setup 6\ISCC.exe'),
    'C:\Program Files (x86)\Inno Setup 6\ISCC.exe',
    'C:\Program Files\Inno Setup 6\ISCC.exe',
    'C:\Program Files\Inno Setup 7\ISCC.exe'
)
$iscc = $isccCandidates | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $iscc) {
    throw 'Не найден ISCC.exe. Установите Inno Setup 6: winget install JRSoftware.InnoSetup'
}

# Inno Setup 6 читает UTF-8 только с BOM; гарантируем его перед компиляцией.
$issBytes = [System.IO.File]::ReadAllBytes($issPath)
if (-not ($issBytes.Length -ge 3 -and $issBytes[0] -eq 0xEF -and $issBytes[1] -eq 0xBB -and $issBytes[2] -eq 0xBF)) {
    $bom = [byte[]](0xEF, 0xBB, 0xBF)
    [System.IO.File]::WriteAllBytes($issPath, $bom + $issBytes)
}

New-Item -ItemType Directory -Force -Path $setupOut | Out-Null
& $iscc `
    "/DProjectRoot=$root" `
    "/DAppImageDir=$appRoot" `
    "/DOutputDir=$setupOut" `
    "/DBrandingDir=$(Join-Path $root 'installer\branding')" `
    "/DAppVersion=$Version" `
    "/DAppVersionNumeric=$numericVersion" `
    $issPath
if ($LASTEXITCODE -ne 0) { throw 'ISCC завершился с ошибкой.' }

$setupExe = Join-Path $setupOut "OldGamesSetup-$Version.exe"
if (-not (Test-Path $setupExe)) { throw "Установщик не найден: $setupExe" }
$sizeMb = [math]::Round((Get-Item $setupExe).Length / 1MB, 1)
Write-Host "Готово: $setupExe ($sizeMb МБ)"
