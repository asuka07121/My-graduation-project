@echo off
setlocal
cd /d "%~dp0"
set "TEMP=%CD%\..\output\ui-temp"
set "TMP=%TEMP%"
set "npm_config_cache=%CD%\..\output\npm-cache"
if not exist "%TEMP%" mkdir "%TEMP%"

where.exe node.exe >nul 2>&1
if errorlevel 1 (
  echo Please install Node.js and npm first.
  pause
  exit /b 1
)

rem If the project is already running, open it without starting a second server.
node -e "const http=require('node:http');const req=http.get('http://127.0.0.1:5173/',res=>{let body='';res.on('data',chunk=>body+=chunk);res.on('end',()=>process.exit(res.statusCode===200&&body.includes('/src/main.js')&&body.includes('/mark.svg')?0:1))});req.on('error',()=>process.exit(1));req.setTimeout(1200,()=>req.destroy())"
if /i "%~1"=="--check" exit /b %errorlevel%
if not errorlevel 1 (
  start "" "http://127.0.0.1:5173/"
  exit /b 0
)
if not exist "node_modules\.bin\vite.cmd" (
  call npm.cmd ci --no-fund --no-audit
  if errorlevel 1 (
    pause
    exit /b 1
  )
)
call npm.cmd run dev -- --open
if errorlevel 1 pause
