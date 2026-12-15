param([ValidateRange(1024,65535)][int]$Port=18083)
$ErrorActionPreference='Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
$jar=Join-Path (Get-Location) 'build\libs\pfs-0.0.1-SNAPSHOT.jar'
if(!(Test-Path $jar)){throw 'Run .\gradlew.bat test bootJar first.'}
Write-Host "Ephemeral demo: http://127.0.0.1:$Port (synthetic data only; Ctrl+C to stop)"
& java.exe -jar $jar --spring.profiles.active=local '--spring.datasource.url=jdbc:h2:mem:statement_demo' --server.address=127.0.0.1 "--server.port=$Port"
exit $LASTEXITCODE
