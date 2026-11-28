@echo off
setlocal
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0.specify\scripts\powershell\commit-push.ps1" %*
exit /b %ERRORLEVEL%