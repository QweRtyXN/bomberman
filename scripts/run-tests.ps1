$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

& "$PSScriptRoot\build.ps1"
$cp = "build/test-classes;build/classes;" + ((Get-ChildItem "lib\*.jar" | ForEach-Object { $_.FullName }) -join ";")
& java --enable-native-access=ALL-UNNAMED -cp $cp com.bomberman.TestRunner
exit $LASTEXITCODE
