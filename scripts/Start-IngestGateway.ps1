param([ValidateRange(1024,65535)][int]$Port=8082,[ValidateRange(1024,65535)][int]$PfsPort=8081)
$ErrorActionPreference='Stop'
if($Port -eq $PfsPort){throw 'Gateway and PFS ports must differ.'}
$java=if($env:JAVA_HOME){Join-Path $env:JAVA_HOME 'bin\java.exe'}else{(Get-Command java -ErrorAction Stop).Source}
$health=Invoke-RestMethod -Uri "http://127.0.0.1:$PfsPort/api/health" -TimeoutSec 5
if($health.status -ne 'UP'){throw 'PFS health check failed.'}
& $java (Join-Path $PSScriptRoot 'IngestGateway.java') $Port $PfsPort
if($LASTEXITCODE -ne 0){throw 'Gateway stopped with an error.'}
