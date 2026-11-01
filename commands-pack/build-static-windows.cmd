@echo off
setlocal
cd /d "%~dp0.."
if not exist "frontend\package.json" (
  echo [ERROR] frontend folder not found.
  exit /b 1
)
cd frontend
call npm install
if errorlevel 1 exit /b 1
call npm run build
if errorlevel 1 exit /b 1
xcopy /E /Y dist\* ..\src\main\resources\static\
cd ..
echo [OK] Static files copied. Run: mvnw.cmd spring-boot:run
echo UI will be at http://localhost:8080
exit /b 0
