@echo off
setlocal
set SCRIPT=%~dp0.specify\scripts\powershell\quality-loop.ps1
if /i "%~1"=="init" (
  powershell -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT%" -Init
  exit /b %ERRORLEVEL%
)
if /i "%~1"=="status" (
  powershell -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT%" -Status
  exit /b %ERRORLEVEL%
)
if /i "%~1"=="run" (
  powershell -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT%" -Orchestrate -Json
  exit /b %ERRORLEVEL%
)
if /i "%~1"=="run-all" (
  powershell -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT%" -Orchestrate -UntilDone -Json
  exit /b %ERRORLEVEL%
)
if /i "%~1"=="auto" (
  set RUNNER=%~dp0.specify\scripts\powershell\quality-loop-runner.ps1
  powershell -NoProfile -ExecutionPolicy Bypass -File "%RUNNER%" -RunUntilDone -MaxReviewRounds 3
  exit /b %ERRORLEVEL%
)
if /i "%~1"=="sync" (
  powershell -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT%" -Sync
  exit /b %ERRORLEVEL%
)
if /i "%~1"=="launch" goto ql_launch
powershell -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT%" %*
exit /b %ERRORLEVEL%

:ql_launch
set "GEN=%~dp0.specify\scripts\powershell\gen-seq-launch.ps1"
if "%~2"=="" (
  echo Usage: quality-loop.cmd launch ^<seq^> [init] [nopick]
  exit /b 1
)
set "SEQ_ARG=%~2"
set "LAUNCH_INIT="
set "LAUNCH_PICK=-Pick"
if /i "%~3"=="init" set "LAUNCH_INIT=-Init"
if /i "%~3"=="nopick" set "LAUNCH_PICK="
if /i "%~4"=="init" set "LAUNCH_INIT=-Init"
if /i "%~4"=="nopick" set "LAUNCH_PICK="
powershell -NoProfile -ExecutionPolicy Bypass -File "%GEN%" -Seq %SEQ_ARG% %LAUNCH_INIT% %LAUNCH_PICK%
exit /b %ERRORLEVEL%