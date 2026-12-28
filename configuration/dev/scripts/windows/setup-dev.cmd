@echo off
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File "%~dp0setup-dev.ps1" %*
exit /b %errorlevel%
