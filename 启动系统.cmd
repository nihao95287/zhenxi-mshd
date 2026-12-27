@echo off
cd /d "%~dp0"
where java >nul 2>&1
if errorlevel 1 (
 echo Please install Java 17 or newer.
 pause
 exit /b 1
)
if not exist target\zhenxi.jar (
 echo Run mvn package first.
 pause
 exit /b 1
)
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File "%~dp0mysql-local.ps1"
if errorlevel 1 goto fail
echo Open http://127.0.0.1:3010 after Spring Boot starts.
java -jar target\zhenxi.jar
:fail
pause
