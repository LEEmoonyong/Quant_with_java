@echo off
setlocal
cd /d "%~dp0..\frontend"
if not exist "package.json" (
  echo [ERROR] frontend\package.json not found.
  exit /b 1
)
echo [Java Backtest] npm install (if needed) and dev server on http://localhost:5173
call npm install
if errorlevel 1 exit /b 1
call npm run dev
exit /b %ERRORLEVEL%
