$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
if (-not (Test-Path (Join-Path $root "pom.xml"))) {
    Write-Error "pom.xml not found. Place commands-pack inside Java_backtest project root."
}
Set-Location $root
Write-Host "[Java Backtest] Starting backend on http://localhost:8080"
& .\mvnw.cmd spring-boot:run
