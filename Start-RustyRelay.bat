@echo off
set "WV2=%LOCALAPPDATA%\Programs\rustyrar-webview2"
if exist "%WV2%\msedgewebview2.exe" (
  set "WEBVIEW2_BROWSER_EXECUTABLE_FOLDER=%WV2%"
)
start "" "%~dp0bin\rustyrelay-desktop.exe"
