param([switch]$Phone,[int]$Port=8081,[ValidateSet('mysql','h2')][string]$Database='mysql')
$ErrorActionPreference='Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
$address=if($Phone){'0.0.0.0'}else{'127.0.0.1'}
Write-Host "PFS: http://localhost:$Port/ (create an account in the browser)"
if($Phone){Write-Host "Connect the phone to the same Wi-Fi. Use the PC IPv4 address with port $Port.";ipconfig}
$profile='local'
$previousUser=$env:PFS_MYSQL_USER
$previousPassword=$env:PFS_MYSQL_PASSWORD
try {
    if($Database -eq 'mysql'){
        $configPath=Join-Path (Get-Location) 'work\mysql-local.json'
        if(-not (Test-Path -LiteralPath $configPath)){throw 'Missing work/mysql-local.json. Configure local MySQL first, or use -Database h2 for the old database.'}
        $config=Get-Content -LiteralPath $configPath -Raw | ConvertFrom-Json
        $env:PFS_MYSQL_USER=$config.username
        $env:PFS_MYSQL_PASSWORD=$config.password
        $profile='mysql-local'
    }
    Write-Host "Database: $Database (profile: $profile)"
    & .\gradlew.bat bootRun "--args=--spring.profiles.active=$profile --server.address=$address --server.port=$Port"
    $result=$LASTEXITCODE
} finally {
    $env:PFS_MYSQL_USER=$previousUser
    $env:PFS_MYSQL_PASSWORD=$previousPassword
}
exit $result
