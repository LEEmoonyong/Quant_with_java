#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT/frontend"
npm install
npm run build
mkdir -p ../src/main/resources/static
cp -r dist/* ../src/main/resources/static/
echo "[OK] Static files copied. Run: ./mvnw spring-boot:run"
echo "UI will be at http://localhost:8080"
