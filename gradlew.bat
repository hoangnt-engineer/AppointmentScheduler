@echo off
setlocal
pushd "%~dp0backend"
call gradlew.bat %*
set EXIT=%ERRORLEVEL%
popd
exit /b %EXIT%