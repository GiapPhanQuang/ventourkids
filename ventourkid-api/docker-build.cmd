@echo off
REM Build API JAR on host, then Docker runtime image (no Maven inside Docker).
setlocal
cd /d "%~dp0"

where mvn >nul 2>&1
if errorlevel 1 (
  echo Maven not found on PATH. Install Maven or use IDE to run: mvn -B -DskipTests package
  exit /b 1
)

echo [1/2] mvn package ...
call mvn -B -DskipTests package
if errorlevel 1 exit /b 1

echo [2/2] docker compose build ventourkid-api ...
cd /d "%~dp0..\..\.."
docker compose build ventourkid-api
if errorlevel 1 exit /b 1

echo Done. Start with: docker compose up -d ventourkid-api
