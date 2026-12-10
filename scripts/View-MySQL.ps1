param([ValidateRange(1,200)][int]$Limit=20)
$ErrorActionPreference='Stop'
$repo=Split-Path $PSScriptRoot -Parent
$config=Get-Content (Join-Path $repo 'work\mysql-local.json') -Raw | ConvertFrom-Json
$mysql='C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe'
if(-not (Test-Path $mysql)){$mysql=(Get-Command mysql -ErrorAction Stop).Source}
$previousPassword=$env:MYSQL_PWD
try {
    $env:MYSQL_PWD=$config.viewerPassword
    Write-Host 'MySQL pfs_local: read-only live view; times: KST (UTC+09:00).'
    & $mysql --no-defaults --host=127.0.0.1 --port=3306 "--user=$($config.viewerUsername)" --ssl-mode=REQUIRED --default-character-set=utf8mb4 --table --database=pfs_local "--execute=SET time_zone='+00:00'; SELECT id,amount,merchant,source,DATE_ADD(received_at, INTERVAL 9 HOUR) AS received_at_kst,DATE_ADD(captured_at, INTERVAL 9 HOUR) AS captured_at_kst,duplicate_suspected,duplicate_of_id,settled,deleted FROM ledger_entries ORDER BY id DESC LIMIT $Limit; SELECT id,amount,merchant,source,DATE_ADD(received_at, INTERVAL 9 HOUR) AS received_at_kst FROM legacy_h2_payments ORDER BY id DESC LIMIT $Limit;"
    if($LASTEXITCODE -ne 0){throw 'MySQL query failed.'}
} finally {$env:MYSQL_PWD=$previousPassword}
