@echo off
cd /d "%~dp0"
if not exist bin\Release\net10.0\BlockIQ.dll (
  dotnet build -c Release
  if errorlevel 1 goto failed
)
echo BlockIQ - http://localhost:5023
echo Press Ctrl+C to stop.
start "" /b powershell.exe -NoProfile -WindowStyle Hidden -Command "for ($i=0;$i -lt 30;$i++){try{if((Invoke-WebRequest -UseBasicParsing -Uri 'http://localhost:5023/api/blocks' -TimeoutSec 1).StatusCode -eq 200){Start-Process 'http://localhost:5023';break}}catch{};Start-Sleep -Milliseconds 400}"
dotnet bin\Release\net10.0\BlockIQ.dll --urls http://localhost:5023
if not errorlevel 1 exit /b
:failed
pause
