# OfferFlow one-click start. ASCII only (PS5 reads scripts as GBK).
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot

function Test-Port([int]$port) {
  $c = New-Object System.Net.Sockets.TcpClient
  try { $c.Connect('127.0.0.1', $port); return $true }
  catch { return $false }
  finally { $c.Close() }
}

Write-Host '[1/4] MySQL service ...' -ForegroundColor Cyan
$svc = Get-Service -Name 'MySQL83' -ErrorAction SilentlyContinue
if ($svc) {
  if ($svc.Status -ne 'Running') {
    try { Start-Service -Name 'MySQL83'; Write-Host '  MySQL83 started.' }
    catch { Write-Host '  FAILED to start MySQL83 - run this script as Administrator, or start it in services.msc' -ForegroundColor Red; exit 1 }
  } else { Write-Host '  MySQL83 already running.' }
} else { Write-Host '  WARNING: MySQL83 service not found, assuming MySQL reachable some other way.' -ForegroundColor Yellow }

Write-Host '[2/4] Redis (6379) ...' -ForegroundColor Cyan
if (Test-Port 6379) {
  Write-Host '  Redis already running.'
} else {
  Start-Process -FilePath (Join-Path $root '.tools\redis\redis-server.exe') `
    -ArgumentList (Join-Path $root '.tools\redis\redis.windows.conf') `
    -WindowStyle Minimized
  Start-Sleep -Seconds 1
  Write-Host '  Redis started (minimized window).'
}

Write-Host '[3/4] Backend (8081) ...' -ForegroundColor Cyan
if (Test-Port 8081) {
  Write-Host '  Backend already running.'
} else {
  Start-Process powershell -ArgumentList '-NoExit', '-ExecutionPolicy', 'Bypass', '-Command',
    "Set-Location '$root'; & '$root\.tools\apache-maven-3.9.9\bin\mvn.cmd' -s '$root\.tools\settings.xml' -f backend\pom.xml spring-boot:run"
  Write-Host '  Backend starting in its own window (first boot ~20s, watch that window for errors)...'
}

Write-Host '[4/4] Frontend (5173) ...' -ForegroundColor Cyan
if (Test-Port 5173) {
  Write-Host '  Frontend already running.'
} else {
  Start-Process powershell -ArgumentList '-NoExit', '-ExecutionPolicy', 'Bypass', '-Command',
    "Set-Location '$root\frontend'; npm run dev"
  Write-Host '  Frontend starting in its own window...'
}

# Wait for backend then open browser
$ok = $false
for ($i = 0; $i -lt 60; $i++) {
  Start-Sleep -Seconds 2
  if (Test-Port 8081) { $ok = $true; break }
}
if ($ok) {
  Write-Host 'Backend is up. Opening http://localhost:5173 ...' -ForegroundColor Green
  Start-Process 'http://localhost:5173'
} else {
  Write-Host 'Backend did not come up within 2 minutes - check the backend window for errors.' -ForegroundColor Red
}
