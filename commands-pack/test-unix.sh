#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
chmod +x mvnw 2>/dev/null || true
echo "[Java Backtest] Running all tests..."
exec ./mvnw test
