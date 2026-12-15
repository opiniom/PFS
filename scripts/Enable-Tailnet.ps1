function Read-TailscaleJson([string]$Command) {
    $proc=New-Object System.Diagnostics.Process
    $proc.StartInfo.FileName=$cli
    $proc.StartInfo.Arguments=$Command
    $proc.StartInfo.UseShellExecute=$false
    $proc.StartInfo.RedirectStandardOutput=$true
    $proc.StartInfo.RedirectStandardError=$true
    $proc.StartInfo.StandardOutputEncoding=[Text.Encoding]::UTF8
    try {
        $null=$proc.Start()
        $errTask=$proc.StandardError.ReadToEndAsync()
        $raw=$proc.StandardOutput.ReadToEnd()
        $proc.WaitForExit()
        if($proc.ExitCode -ne 0 -or [string]::IsNullOrWhiteSpace($raw)){
            throw "Tailscale $Command failed. Check service and administrator access."
        }
        try { return (ConvertFrom-Json -InputObject $raw -ErrorAction Stop) }
        catch { throw 'Tailscale returned invalid JSON.' }
    } finally { $proc.Dispose() }
}
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$cli=Join-Path $env:ProgramFiles 'Tailscale\tailscale.exe'
if(!(Test-Path $cli)){
    $file=Join-Path $root 'work\ops\tailscale.msi'
    $sig=Get-AuthenticodeSignature $file
    if($sig.Status -ne 'Valid' -or $sig.SignerCertificate.Subject -notmatch '^CN=Tailscale Inc\.,'){throw 'Invalid Tailscale signature'}
    $installer=Start-Process msiexec.exe -ArgumentList "/i ""$file"" /passive /norestart" -Wait -PassThru
    if($installer.ExitCode -notin 0,3010){throw "MSI error $($installer.ExitCode)"}
    if($installer.ExitCode -eq 3010){throw 'Reboot required, then run this script again'}
}
if((Get-Service Tailscale).StartType -ne 'Automatic'){Set-Service Tailscale -StartupType Automatic}
if((Get-Service Tailscale).Status -ne 'Running'){Start-Service Tailscale}
$status=Read-TailscaleJson "status --json"
if($status.BackendState -ne 'Running'){
    & $cli up --unattended
    if($LASTEXITCODE){throw 'Tailscale login required'}
}
$status=Read-TailscaleJson "status --json"
if($status.BackendState -ne 'Running'){throw 'Tailscale is not connected'}
function Test-PfsServeRoute($Config,[string]$DnsName){
    if(!$DnsName){return $false}
    $endpoint=$DnsName.TrimEnd('.') + ':443'
    return ($Config.TCP.'443'.HTTPS -eq $true -and
        $Config.Web.$endpoint.Handlers.'/'.Proxy -ceq 'http://127.0.0.1:8081' -and
        !$Config.AllowFunnel.$endpoint)
}
$current=Read-TailscaleJson "serve status --json"
if($null -eq $current){throw "Cannot check Serve configuration"}
if($current.TCP -or $current.Web -or $current.AllowFunnel){
    & $cli serve status
    if(Test-PfsServeRoute $current $status.Self.DNSName){
        Write-Host 'PFS HTTPS route already configured. No changes made.'
        return
    }
    throw 'Different routing or Funnel detected. Existing configuration preserved.'
}
$record=Get-Content (Join-Path $root 'work\ops\pfs-8081.json') -Raw | ConvertFrom-Json
$p=Get-Process -Id $record.id
$listener=Get-NetTCPConnection -LocalAddress 127.0.0.1 -LocalPort 8081 -State Listen
if($listener.OwningProcess -ne $p.Id -or $p.StartTime.ToUniversalTime().Ticks -ne $record.ticks -or $record.path -ne $p.Path){
    throw 'Start the updated PFS build with Server.ps1 first'
}
$local='http://127.0.0.1:8081'
if((Invoke-RestMethod "$local/api/health").status -ne 'UP'){throw 'PFS unavailable'}
& $cli serve --bg --https=443 $local
if($LASTEXITCODE){throw 'Check HTTPS approval and Serve permissions'}
& $cli serve status
