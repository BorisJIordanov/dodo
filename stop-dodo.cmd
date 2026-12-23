@echo off
rem Stops dodo. What was saved in it stays for the next start.
setlocal
title dodo
cd /d "%~dp0"

docker compose -f compose.demo.yml stop
if errorlevel 1 (
  echo.
  echo dodo could not be stopped. If Docker Desktop is closed, dodo is not running anyway.
) else (
  echo.
  echo dodo has stopped. Open start-dodo.cmd to start it again with everything still there.
)
echo.
pause
