@echo off
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File "%~dp0start-backends.ps1" %*
exit /b %errorlevel%
