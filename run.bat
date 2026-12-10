@echo off
cd /d "%~dp0"
if not exist out mkdir out
javac -d out backend\*.java
if errorlevel 1 pause & exit /b 1
echo Starting server... open http://localhost:8080
java -cp out Server
pause
