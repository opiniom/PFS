param([ValidateRange(1,200)][int]$Limit=20,[ValidateSet('auto','mysql','h2')][string]$Database='auto')
$ErrorActionPreference='Stop'
$repo=Split-Path $PSScriptRoot -Parent
if($Database -eq 'mysql' -or ($Database -eq 'auto' -and (Test-Path (Join-Path $repo 'work\mysql-local.json')))){
    & (Join-Path $PSScriptRoot 'View-MySQL.ps1') -Limit $Limit
    return
}
$db=Join-Path $repo 'data\pfs.mv.db'
if(-not (Test-Path -LiteralPath $db)){throw "DB file not found: $db"}
$h2Root=Join-Path $env:USERPROFILE '.gradle\caches\modules-2\files-2.1\com.h2database\h2'
$h2=Get-ChildItem -LiteralPath $h2Root -Recurse -Filter 'h2-*.jar' | Where-Object {$_.Name -notmatch '-(sources|javadoc)\.jar$'} | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if(-not $h2){throw 'H2 driver not found. Build the project first.'}
$java=Join-Path $env:USERPROFILE '.jdks\openjdk-17.0.2\bin\java.exe'
if(-not (Test-Path -LiteralPath $java)){$java=(Get-Command java -ErrorAction Stop).Source}
$dbBase=(Join-Path $repo 'data\pfs').Replace('\','/')
$url="jdbc:h2:file:${dbBase};IFEXISTS=TRUE;ACCESS_MODE_DATA=r"
Write-Host "Read-only DB: $db"
Write-Host 'Stop PFS and disconnect the IntelliJ database connection before running this script.'
Write-Host 'LEDGER_ENTRIES = current ledger; PAYMENTS = legacy payment receiver.'
$sql="SELECT id,amount,merchant,source,received_at,settled,deleted FROM ledger_entries ORDER BY id DESC LIMIT $Limit; SELECT id,amount,merchant,source,received_at FROM payments ORDER BY id DESC LIMIT $Limit;"
# Windows PowerShell 5.1 drops empty native arguments. Keep an explicit
# quoted empty argument for its legacy marshaller; PowerShell 7 preserves ''.
$passwordArg=''
if($PSVersionTable.PSVersion.Major -lt 7 -or $PSNativeCommandArgumentPassing -eq 'Legacy'){$passwordArg='""'}
& $java '-Dfile.encoding=UTF-8' -cp $h2.FullName org.h2.tools.Shell -url $url -user sa -password $passwordArg -sql $sql
if($LASTEXITCODE -ne 0){throw 'DB query failed. If the file is locked, stop PFS and disconnect other database tools.'}
