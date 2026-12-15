param([ValidateRange(1024,65535)][int]$Port=8081,[switch]$Stop,[switch]$SkipAI)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
Set-Location $root
$ops=Join-Path $root 'work\ops'
New-Item -ItemType Directory -Force $ops | Out-Null
function Test-LocalPort([int]$Number) {
    $socket=New-Object Net.Sockets.TcpClient
    try { $socket.Connect('127.0.0.1',$Number); return $true }
    catch { return $false } finally { $socket.Dispose() }
}
function Start-ManagedProcess($Name,$Exe,$Arguments) {
    $p=Start-Process -FilePath $Exe -ArgumentList $Arguments -WindowStyle Hidden -PassThru -RedirectStandardOutput "$ops\$Name.out" -RedirectStandardError "$ops\$Name.err"
    @{id=$p.Id; ticks=$p.StartTime.ToUniversalTime().Ticks; path=$p.Path} | ConvertTo-Json | Set-Content "$ops\$Name.json"
}
if($Stop){
    foreach($name in "pfs-$Port",'ollama'){
        if($name -eq 'ollama' -and $SkipAI){continue}
        $file="$ops\$name.json"
        if(!(Test-Path $file)){continue}
        $record=Get-Content $file -Raw | ConvertFrom-Json
        $p=Get-Process -Id $record.id -ErrorAction SilentlyContinue
        if(!$p -and (Test-LocalPort $(if($name -eq "ollama"){11434}else{$Port}))){throw "Cannot access running process for $name. Keeping PID record."}
        if($p){
            if($p.StartTime.ToUniversalTime().Ticks -ne $record.ticks -or $p.Path -ne $record.path){throw 'Process identity mismatch'}
            Stop-Process -InputObject $p
        }
        Remove-Item -LiteralPath $file
    }
    return
}
if(!$SkipAI -and !(Test-LocalPort 11434) -and (Test-Path work\ollama\ollama.exe)){
    $env:OLLAMA_HOST='127.0.0.1:11434'
    $env:OLLAMA_NO_CLOUD='1'
    $env:OLLAMA_MODELS=Join-Path $env:USERPROFILE '.ollama\models'
    Start-ManagedProcess ollama "$root\work\ollama\ollama.exe" 'serve'
}
if(Test-LocalPort $Port){Write-Warning "Port $Port occupied, leaving existing process alone";return}
for($i=0;$i -lt 60 -and !(Test-LocalPort 3306);$i++){Start-Sleep 2}
if(!(Test-LocalPort 3306)){throw 'MySQL unavailable'}
# Promote the verified build only after the original JVM has released the live JAR.
if($Port -eq 8081 -and (Test-Path "$ops\pfs.next.jar")){
    $expected=(Get-Content "$ops\pfs.next.sha256" -Raw).Trim()
    if($expected -ne (Get-FileHash "$ops\pfs.next.jar" -Algorithm SHA256).Hash){throw 'Staged JAR checksum mismatch'}
    $backup=Join-Path $ops ("pfs-before-"+[guid]::NewGuid().ToString('N')+".jar")
    [IO.File]::Replace("$ops\pfs.next.jar","$ops\pfs.jar",$backup)
}
$config=Get-Content work\mysql-local.json -Raw -Encoding UTF8 | ConvertFrom-Json
$jar=Resolve-Path 'work\ops\pfs.jar'
$oldUser=$env:PFS_MYSQL_USER
$oldPassword=$env:PFS_MYSQL_PASSWORD
try{
    $env:PFS_MYSQL_USER=$config.username
    $env:PFS_MYSQL_PASSWORD=$config.password
    Start-ManagedProcess "pfs-$Port" (Get-Command java.exe).Source "-jar ""$jar"" --spring.profiles.active=mysql-local --server.address=127.0.0.1 --server.port=$Port"
}finally{
    $env:PFS_MYSQL_USER=$oldUser
    $env:PFS_MYSQL_PASSWORD=$oldPassword
}
for($i=0;$i -lt 90;$i++){
    if(Test-LocalPort $Port){
        $record=Get-Content "$ops\pfs-$Port.json" -Raw | ConvertFrom-Json
        $process=Get-Process -Id $record.id
        if($process.StartTime.ToUniversalTime().Ticks -ne $record.ticks){throw 'Process changed'}
        try{
            if((Invoke-RestMethod "http://127.0.0.1:$Port/api/health" -TimeoutSec 3).status -eq 'UP'){
                Write-Output "PFS ready on 127.0.0.1:$Port"
                return
            }
        }catch{}
    }
    Start-Sleep 1
}
throw "Startup timeout. Check work/ops/pfs-$Port.out"
