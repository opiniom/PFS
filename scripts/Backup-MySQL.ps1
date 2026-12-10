$ErrorActionPreference='Stop'
$repo=Split-Path $PSScriptRoot -Parent
$config=Get-Content (Join-Path $repo 'work\mysql-local.json') -Raw | ConvertFrom-Json
$directory=Join-Path $repo 'work\backups'
New-Item -ItemType Directory -Path $directory -Force | Out-Null
$file=Join-Path $directory ('pfs-mysql-'+(Get-Date -Format 'yyyyMMdd-HHmmss')+'-'+[guid]::NewGuid().ToString('N').Substring(0,8)+'.sql')
$previousPassword=$env:MYSQL_PWD
try {
    $env:MYSQL_PWD=$config.password
    & 'C:\Program Files\MySQL\MySQL Server 8.4\bin\mysqldump.exe' --no-defaults --host=127.0.0.1 --port=3306 "--user=$($config.username)" --ssl-mode=REQUIRED --single-transaction --no-tablespaces --set-gtid-purged=OFF --default-character-set=utf8mb4 "--result-file=$file" pfs_local
    if($LASTEXITCODE -ne 0){throw "Backup failed; incomplete output may remain at $file"}
    Write-Host "MySQL backup created: $file"
} finally {$env:MYSQL_PWD=$previousPassword}
