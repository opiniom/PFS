param([string]$Destination)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$database=Join-Path $root 'data\pfs.mv.db'
if(!(Test-Path -LiteralPath $database)){throw 'No local database exists yet.'}
if(!$Destination){$Destination=Join-Path $root ('work\backups\pfs-'+(Get-Date -Format 'yyyyMMdd-HHmmss')+'.mv.db')}
$Destination=[IO.Path]::GetFullPath($Destination)
New-Item -ItemType Directory -Force (Split-Path $Destination) | Out-Null
$sourceStream=[IO.File]::Open($database,[IO.FileMode]::Open,[IO.FileAccess]::Read,[IO.FileShare]::None)
try {$targetStream=[IO.File]::Open($Destination,[IO.FileMode]::CreateNew,[IO.FileAccess]::Write,[IO.FileShare]::None);try{$sourceStream.CopyTo($targetStream)}finally{$targetStream.Dispose()}}finally{$sourceStream.Dispose()}
Write-Host "Backup created: $Destination"
