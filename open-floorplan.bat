@echo off
setlocal
set "FLOORPLAN=%~dp0floorplan\process.html"
if not exist "%FLOORPLAN%" (
    echo Floorplan not found: "%FLOORPLAN%"
    pause
    exit /b 1
)
start "" "%FLOORPLAN%"
