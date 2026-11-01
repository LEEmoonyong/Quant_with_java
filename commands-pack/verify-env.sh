#!/usr/bin/env bash
echo "=== Java Backtest — Environment Check ==="
ok=0

check() {
  local name="$1"
  local cmd="$2"
  if command -v "$cmd" >/dev/null 2>&1; then
    echo "[OK] $name: $($cmd --version 2>/dev/null | head -n1 || $cmd -version 2>/dev/null | head -n1)"
  else
    echo "[MISSING] $name ($cmd)"
    ok=1
  fi
}

check "Java" java
check "Node.js" node
check "npm" npm

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
if [[ -f "$ROOT/pom.xml" ]]; then
  echo "[OK] Project root: $ROOT"
else
  echo "[WARN] pom.xml not found in parent of commands-pack"
fi

if [[ $ok -eq 0 ]]; then
  echo ""
  echo "Ready to run backend and frontend."
else
  echo ""
  echo "Install missing tools (Java 17+, Node 18+)."
  exit 1
fi
