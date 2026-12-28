@echo off
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File "%~dp0start-frontend.ps1" %*
exit /b %errorlevel%
