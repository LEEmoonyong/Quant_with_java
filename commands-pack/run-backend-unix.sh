#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
if [[ ! -f pom.xml ]]; then
  echo "[ERROR] pom.xml not found. Keep commands-pack inside Java_backtest project." >&2
  exit 1
fi
chmod +x mvnw 2>/dev/null || true
echo "[Java Backtest] Starting backend on http://localhost:8080"
exec ./mvnw spring-boot:run
