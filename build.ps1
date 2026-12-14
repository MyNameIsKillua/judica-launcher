# Builds the Judica Launcher: compile, self-test, then package with jpackage.
#   dist\Judica Launcher\                     app folder with its own Java runtime
#   dist\Judica-Launcher-<v>-portable.zip     that folder zipped (no installation needed)
#   dist\Judica-Launcher-Setup-<v>.exe        installer (needs WiX 3 in .tools\wix or on PATH)
#   dist\Judica-Launcher-<v>.msi              the same as MSI, for the launcher's own update
# Needs a JDK 21 or newer (with jpackage). Nothing is downloaded by this script.
param(
    [string]$Jdk = $env:JAVA_HOME,
    [switch]$SkipInstaller
)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
Set-Location $root

if (-not $Jdk -or -not (Test-Path (Join-Path $Jdk 'bin\jpackage.exe'))) {
    $Jdk = Get-ChildItem 'C:\Program Files\Eclipse Adoptium', "$env:USERPROFILE\.jdks" -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -match '^jdk-(2[1-9]|[3-9]\d)' -and (Test-Path (Join-Path $_.FullName 'bin\jpackage.exe')) } |
        Sort-Object Name -Descending | Select-Object -First 1 -ExpandProperty FullName
}
if (-not $Jdk) { throw 'Kein JDK 21+ mit jpackage gefunden. -Jdk <Pfad> angeben.' }
$bin = Join-Path $Jdk 'bin'
Write-Host "JDK: $Jdk"

$version = (Select-String -Path 'src\main\java\dev\judica\launcher\Env.java' -Pattern 'VERSION = "([^"]+)"').Matches[0].Groups[1].Value
Write-Host "Launcher-Version: $version"

$build = Join-Path $root 'build'
$dist = Join-Path $root 'dist'
Remove-Item $build, $dist -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force "$build\classes", "$build\test-classes", "$build\jar", $dist | Out-Null

function Invoke-Tool([string]$exe, [string[]]$arguments) {
    # Native tools write warnings to stderr; in Windows PowerShell that must not count as a failure, only the exit code does.
    $ErrorActionPreference = 'Continue'
    & (Join-Path $bin $exe) @arguments 2>&1 | ForEach-Object { "$_" }
    if ($LASTEXITCODE -ne 0) { throw "$exe fehlgeschlagen (Exit $LASTEXITCODE)" }
}

$main = Get-ChildItem 'src\main\java' -Recurse -Filter *.java | ForEach-Object FullName
Invoke-Tool 'javac.exe' (@('--release', '21', '-encoding', 'UTF-8', '-Xlint:all,-serial,-this-escape', '-d', "$build\classes") + $main)
$tests = Get-ChildItem 'src\test\java' -Recurse -Filter *.java | ForEach-Object FullName
Invoke-Tool 'javac.exe' (@('--release', '21', '-encoding', 'UTF-8', '-cp', "$build\classes", '-d', "$build\test-classes") + $tests)
Invoke-Tool 'java.exe' @('-cp', "$build\classes;$build\test-classes", 'dev.judica.launcher.SelfTest', $root)

Invoke-Tool 'jar.exe' @('--create', '--file', "$build\jar\judica-launcher.jar", '--main-class', 'dev.judica.launcher.Main', '-C', "$build\classes", '.')
Invoke-Tool 'java.exe' @('-cp', "$build\classes", 'dev.judica.launcher.ui.IconExport', "$build\judica.ico")

$common = @('--name', 'Judica Launcher', '--app-version', $version, '--vendor', 'Judica',
    '--description', 'Judica: Trial of Gods - Launcher', '--icon', "$build\judica.ico", '--dest', $dist)
Invoke-Tool 'jpackage.exe' ($common + @('--type', 'app-image', '--input', "$build\jar", '--main-jar', 'judica-launcher.jar',
    '--main-class', 'dev.judica.launcher.Main',
    '--add-modules', 'java.base,java.desktop,java.net.http,jdk.crypto.ec,jdk.charsets',
    '--jlink-options', '--strip-debug --no-header-files --no-man-pages --strip-native-commands',
    '--java-options', '-Dfile.encoding=UTF-8 -Dsun.java2d.uiScale.enabled=true'))

$zip = Join-Path $dist "Judica-Launcher-$version-portable.zip"
Compress-Archive -Path (Join-Path $dist 'Judica Launcher') -DestinationPath $zip
Write-Host "Portable: $zip"

if (-not $SkipInstaller) {
    $wix = Join-Path $root '.tools\wix'
    if (Test-Path (Join-Path $wix 'candle.exe')) { $env:PATH = "$wix;$env:PATH" }
    if (-not (Get-Command candle.exe -ErrorAction SilentlyContinue)) {
        Write-Warning 'WiX 3 nicht gefunden (.tools\wix oder PATH): kein Installer gebaut.'
    } else {
        Invoke-Tool 'jpackage.exe' ($common + @('--type', 'exe', '--app-image', (Join-Path $dist 'Judica Launcher'),
            '--win-per-user-install', '--win-menu', '--win-menu-group', 'Judica', '--win-shortcut',
            '--win-upgrade-uuid', '6f1d8e0a-4c47-4f0e-9a3c-2b7d5e8f9a11'))
        $setup = Join-Path $dist "Judica-Launcher-Setup-$version.exe"
        Move-Item (Join-Path $dist "Judica Launcher-$version.exe") $setup -Force
        Write-Host "Installer: $setup"
        # the same package as MSI, for the launcher's own update (Updater: msiexec /qn, per user, same upgrade code)
        Invoke-Tool 'jpackage.exe' ($common + @('--type', 'msi', '--app-image', (Join-Path $dist 'Judica Launcher'),
            '--win-per-user-install', '--win-menu', '--win-menu-group', 'Judica', '--win-shortcut',
            '--win-upgrade-uuid', '6f1d8e0a-4c47-4f0e-9a3c-2b7d5e8f9a11'))
        $msi = Join-Path $dist "Judica-Launcher-$version.msi"
        Move-Item (Join-Path $dist "Judica Launcher-$version.msi") $msi -Force
        $sha1 = (Get-FileHash $msi -Algorithm SHA1).Hash.ToLower()
        Write-Host "Update-Paket: $msi (SHA-1 $sha1)"
    }
}
Get-ChildItem $dist | Format-Table Name, Length
