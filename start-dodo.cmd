@echo off
rem Starts dodo with sample data and opens it in the browser. Needs only Docker Desktop.
setlocal
title dodo
cd /d "%~dp0"

if not exist compose.demo.yml (
  echo The rest of dodo is not next to this file.
  echo If you opened it from inside a ZIP file, right-click the ZIP, choose "Extract All",
  echo and open start-dodo.cmd from the new folder.
  goto failed
)

docker --version >nul 2>&1
if errorlevel 1 (
  echo dodo needs a free program called Docker Desktop, and this computer does not have it yet.
  echo.
  echo   1. Download it from https://www.docker.com/products/docker-desktop/
  echo   2. Install it, and restart the computer if it asks you to.
  echo   3. Open Docker Desktop once and wait until it says that it is running.
  echo   4. Open start-dodo.cmd again.
  goto failed
)

:engine
docker info >nul 2>&1
if errorlevel 1 (
  echo Docker Desktop is installed, but it is not running.
  echo Open it from the Start menu and wait until it says that it is running.
  echo Then press a key here to go on, or close this window to stop.
  pause >nul
  echo.
  goto engine
)

echo Starting dodo. The first time it downloads and builds everything, which can take
echo several minutes. After that it is quick. Please keep this window open.
echo.
docker compose -f compose.demo.yml up --detach --build --wait --wait-timeout 300
if errorlevel 1 (
  echo.
  echo dodo did not start. The reason is in the lines above. The usual ones are:
  echo.
  echo   "port is already allocated" or "ports are not available":
  echo       another program uses port 8080. Close it and try again.
  echo   "failed to resolve", "timeout" or "no such host":
  echo       there is no internet connection, or something blocks it.
  echo   "no space left on device":
  echo       the disk is full.
  echo.
  echo If it is something else, send a picture of this window to Claude.
  goto failed
)

start "" http://localhost:8080/
echo.
echo dodo is running, and it has opened in your browser.
echo.
echo   Website        http://localhost:8080/
echo   Staff screens  http://localhost:8080/console/
echo   Drivers' app   http://localhost:8080/app/
echo.
echo   Sign in as     admin@dodo.example      for everything
echo                  operator@dodo.example   for the gate
echo                  driver@dodo.example     for the drivers' app
echo   Password       dodo-parking
echo.
echo You can close this window, and dodo keeps running. To stop it, open stop-dodo.cmd.
echo.
pause
exit /b 0

:failed
echo.
pause
exit /b 1
