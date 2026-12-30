@echo off
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File "%~dp0demarrer.ps1" %*
set "cmExitCode=%errorlevel%"
if not "%cmExitCode%"=="0" pause
exit /b %cmExitCode%
