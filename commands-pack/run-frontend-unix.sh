#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT/frontend"
if [[ ! -f package.json ]]; then
  echo "[ERROR] frontend/package.json not found." >&2
  exit 1
fi
echo "[Java Backtest] npm install and dev server on http://localhost:5173"
npm install
exec npm run dev
