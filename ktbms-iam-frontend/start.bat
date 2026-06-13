@echo off
echo Starting KTBMS IAM UI Frontend...
echo.
echo Please ensure that:
echo 1. The Spring Boot backend is running on http://localhost:8080
echo 2. You have Node.js installed to use npx
echo.
echo Press Ctrl+C to stop the server.
echo.
npx serve -p 5500
pause
