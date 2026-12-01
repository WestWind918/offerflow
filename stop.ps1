# OfferFlow stop: kill by listening port. Leaves MySQL service untouched.
foreach ($port in @(5173, 8081, 6379)) {
  $conns = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
  foreach ($c in $conns) {
    $proc = Get-Process -Id $c.OwningProcess -ErrorAction SilentlyContinue
    if ($proc) {
      Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue
      Write-Host "port $port -> killed '$($proc.ProcessName)' (pid $($proc.Id))"
    }
  }
}
Write-Host 'Done. MySQL service still running (that is normal).' -ForegroundColor Green
