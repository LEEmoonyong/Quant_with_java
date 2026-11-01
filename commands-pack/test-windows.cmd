@echo off
setlocal
cd /d "%~dp0.."
if not exist "pom.xml" (
  echo [ERROR] pom.xml not found.
  exit /b 1
)
echo [Java Backtest] Running all tests...
call mvnw.cmd test
exit /b %ERRORLEVEL%
