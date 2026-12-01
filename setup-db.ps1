# Local DB setup: safe root password input, create schema + dedicated app user.
# Usage: powershell -ExecutionPolicy Bypass -File .\setup-db.ps1
$ErrorActionPreference = 'Stop'
$mysqlExe = 'D:\mysql\bin\mysql.exe'
$projDir  = $PSScriptRoot

if (-not (Test-Path $mysqlExe)) { throw "mysql.exe not found: $mysqlExe" }

# Read app account + password from .env (dedicated user, not root)
$envPath = Join-Path $projDir '.env'
if (-not (Test-Path $envPath)) { throw ".env not found: $envPath" }
$envMap = @{}
foreach ($line in Get-Content $envPath) {
  if ($line -match '^\s*([A-Z_]+)\s*=\s*(.*)$') { $envMap[$matches[1]] = $matches[2].Trim() }
}
$dbName = $envMap['DB_NAME']
$dbUser = $envMap['DB_USER']
$dbPass = $envMap['DB_PASSWORD']
if (-not $dbName -or -not $dbUser -or -not $dbPass) { throw '.env missing DB_NAME/DB_USER/DB_PASSWORD' }

Write-Host "Target DB: $dbName   App user: $dbUser" -ForegroundColor Cyan
$secure = Read-Host "Enter MySQL root password (hidden)" -AsSecureString
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
$rootPwd = [Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)
[Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)

# Temp defaults file so password never appears in command line or history
$tmp = Join-Path $env:TEMP ("mysql_" + [guid]::NewGuid().ToString('N') + ".cnf")
try {
  Set-Content -Path $tmp -Value "[client]`nuser=root`npassword=$rootPwd" -Encoding ascii

  $schema = (Join-Path $projDir 'sql\schema.sql') -replace '\\','/'
  Write-Host "Running schema.sql ..." -ForegroundColor Cyan
  & $mysqlExe --defaults-extra-file=$tmp -e "source $schema"
  if ($LASTEXITCODE -ne 0) { throw "schema.sql failed" }

  Write-Host "Creating app user and grants ..." -ForegroundColor Cyan
  $sql1 = "CREATE USER IF NOT EXISTS '$dbUser'@'localhost' IDENTIFIED BY '$dbPass';"
  $sql2 = "CREATE USER IF NOT EXISTS '$dbUser'@'%' IDENTIFIED BY '$dbPass';"
  $sql3 = "GRANT ALL PRIVILEGES ON $dbName.* TO '$dbUser'@'localhost';"
  $sql4 = "GRANT ALL PRIVILEGES ON $dbName.* TO '$dbUser'@'%';"
  $sql5 = "FLUSH PRIVILEGES;"
  & $mysqlExe --defaults-extra-file=$tmp -e "$sql1 $sql2 $sql3 $sql4 $sql5"
  if ($LASTEXITCODE -ne 0) { throw "create user failed" }
} finally {
  Remove-Item $tmp -Force -ErrorAction SilentlyContinue
}

# Verify with the dedicated account (no root password needed now)
Write-Host "Verifying app user connection ..." -ForegroundColor Cyan
$tmp2 = Join-Path $env:TEMP ("mysqlv_" + [guid]::NewGuid().ToString('N') + ".cnf")
try {
  Set-Content -Path $tmp2 -Value "[client]`nuser=$dbUser`npassword=$dbPass" -Encoding ascii
  $q = "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$dbName';"
  $tables = & $mysqlExe --defaults-extra-file=$tmp2 -N -e $q
  if ($LASTEXITCODE -ne 0) { throw "app user connection failed" }
  Write-Host "DONE. DB '$dbName' ready with $($tables.Trim()) tables." -ForegroundColor Green
  Write-Host "Next: run OfferFlowApplication in IDEA with working dir = $projDir" -ForegroundColor Green
} finally {
  Remove-Item $tmp2 -Force -ErrorAction SilentlyContinue
}
