$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

New-Item -ItemType Directory -Force -Path "lib", "build/classes", "build/test-classes" | Out-Null

$jars = @(
    @{ Name = "sqlite-jdbc-3.49.1.0.jar"; Url = "https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.49.1.0/sqlite-jdbc-3.49.1.0.jar" },
    @{ Name = "slf4j-api-2.0.16.jar"; Url = "https://repo1.maven.org/maven2/org/slf4j/slf4j-api/2.0.16/slf4j-api-2.0.16.jar" },
    @{ Name = "slf4j-nop-2.0.16.jar"; Url = "https://repo1.maven.org/maven2/org/slf4j/slf4j-nop/2.0.16/slf4j-nop-2.0.16.jar" }
)
foreach ($j in $jars) {
    $dest = Join-Path "lib" $j.Name
    if (-not (Test-Path $dest)) {
        Write-Host "Downloading $($j.Name)..."
        Invoke-WebRequest -Uri $j.Url -OutFile $dest -UseBasicParsing
    }
}

$cp = (Get-ChildItem "lib\*.jar" | ForEach-Object { $_.FullName }) -join ";"

Write-Host "Copying resources (fonts)..."
if (Test-Path "src\main\resources") {
    Copy-Item -Path "src\main\resources\*" -Destination "build\classes" -Recurse -Force
}

Write-Host "Compiling main sources (--release 17)..."
$mainFiles = Get-ChildItem -Path "src\main\java" -Filter "*.java" -Recurse | ForEach-Object { $_.FullName }
& javac --release 17 -encoding UTF-8 -cp $cp -d "build/classes" $mainFiles
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "Compiling test sources (--release 17)..."
$testFiles = Get-ChildItem -Path "src\test\java" -Filter "*.java" -Recurse | ForEach-Object { $_.FullName }
& javac --release 17 -encoding UTF-8 -cp "build/classes;$cp" -d "build/test-classes" $testFiles
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "Build succeeded!" -ForegroundColor Green
