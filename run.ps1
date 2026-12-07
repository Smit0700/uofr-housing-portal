# Compiles the Java sources and starts the server.
#   .\run.ps1                                  start the web server
#   .\run.ps1 create-admin <username> <password>   add or reset a staff login
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

$jar = Get-ChildItem -Path lib -Filter 'mysql-connector-*.jar' -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $jar) {
    Write-Host "MySQL Connector/J jar not found in the lib folder. See README.md, step 3." -ForegroundColor Red
    exit 1
}

New-Item -ItemType Directory -Force -Path out | Out-Null
$sources = Get-ChildItem -Path src -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac -encoding UTF-8 -d out $sources
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

java -cp "out;$($jar.FullName)" society.App @args
