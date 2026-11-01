@echo off
setlocal
cd /d "%~dp0.."
if not exist "pom.xml" (
  echo [ERROR] pom.xml not found. Run from Java_backtest project root or keep commands-pack inside the project.
  exit /b 1
)
echo [Java Backtest] Starting backend on http://localhost:8080
call mvnw.cmd spring-boot:run
exit /b %ERRORLEVEL%
