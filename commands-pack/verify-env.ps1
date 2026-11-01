Write-Host "=== Java Backtest — Environment Check ===" -ForegroundColor Cyan
$ok = $true

function Test-Cmd($name, $cmd) {
    $item = Get-Command $cmd -ErrorAction SilentlyContinue
    if ($item) {
        Write-Host "[OK] $name found: $($item.Source)" -ForegroundColor Green
        try {
            & $cmd --version 2>$null | Select-Object -First 1
        } catch {
            & $cmd -version 2>$null | Select-Object -First 1
        }
    } else {
        Write-Host "[MISSING] $name ($cmd)" -ForegroundColor Red
        $script:ok = $false
    }
}

Test-Cmd "Java" "java"
Test-Cmd "Node.js" "node"
Test-Cmd "npm" "npm"

$root = Split-Path -Parent $PSScriptRoot
if (Test-Path (Join-Path $root "pom.xml")) {
    Write-Host "[OK] Project root: $root" -ForegroundColor Green
} else {
    Write-Host "[WARN] pom.xml not found in parent of commands-pack" -ForegroundColor Yellow
}

if ($ok) { Write-Host "`nReady to run backend and frontend." -ForegroundColor Green }
else { Write-Host "`nInstall missing tools (Java 17+, Node 18+)." -ForegroundColor Yellow }
