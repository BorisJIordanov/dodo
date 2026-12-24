@echo off
rem Starts three parkings in a Docker cluster and shows them in the browser. Needs only Docker Desktop.
setlocal
title dodo cluster
chcp 65001 >nul
cd /d "%~dp0"

if not exist cluster\cluster.sh (
  echo The rest of dodo is not next to this file.
  echo If you opened it from inside a ZIP file, right-click the ZIP, choose "Extract All",
  echo and open start-cluster.cmd from the new folder.
  goto failed
)

docker --version >nul 2>&1
if errorlevel 1 (
  echo dodo needs a free program called Docker Desktop, and this computer does not have it yet.
  echo.
  echo   1. Download it from https://www.docker.com/products/docker-desktop/
  echo   2. Install it, and restart the computer if it asks you to.
  echo   3. Open Docker Desktop once and wait until it says that it is running.
  echo   4. Open start-cluster.cmd again.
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

rem The work itself is in cluster.sh. It runs in a container that may give orders to Docker.
set RUN=docker run --rm -it -v /var/run/docker.sock:/var/run/docker.sock -v "%cd%:/dodo" -w /dodo docker:29-cli sh cluster/cluster.sh

%RUN% start
if errorlevel 1 (
  echo.
  echo The cluster did not start. The reason is in the lines above.
  goto failed
)

start "" http://localhost:8090/
%RUN% menu
echo.
echo Open start-cluster.cmd again to come back to the menu.
echo.
pause
exit /b 0

:failed
echo.
pause
exit /b 1
