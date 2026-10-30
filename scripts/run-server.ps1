$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

if (-not (Test-Path "build\classes")) {
    & "$PSScriptRoot\build.ps1"
}
$cp = "build/classes;" + ((Get-ChildItem "lib\*.jar" | ForEach-Object { $_.FullName }) -join ";")
& java --enable-native-access=ALL-UNNAMED -cp $cp com.bomberman.server.ServerMain @args
