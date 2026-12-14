param([ValidateRange(1024,65535)][int]$GatewayPort=8082)
$ErrorActionPreference='Stop'
$binary=Join-Path $env:ProgramFiles 'Tailscale\tailscale.exe'
if(-not (Test-Path -LiteralPath $binary)){throw 'Install Tailscale: winget install --id Tailscale.Tailscale --exact.'}
$stateText=& $binary status --json
if($LASTEXITCODE -ne 0){throw 'Tailscale is not ready. Sign in using the Tailscale app.'}
$state=$stateText | ConvertFrom-Json
if($state.BackendState -ne 'Running'){throw 'Sign in using the Tailscale app first.'}
$base="http://127.0.0.1:$GatewayPort"
$health=Invoke-RestMethod -Uri "$base/api/health" -TimeoutSec 5
if($health.status -ne 'UP'){throw 'Gateway health check failed.'}
# Refuse to expose the full PFS application accidentally.
try {
    $null=Invoke-WebRequest -Uri "$base/" -UseBasicParsing -TimeoutSec 5
    throw 'Refusing to expose a web application. Use Start-IngestGateway.ps1 first.'
} catch {
    if(-not $_.Exception.Response -or [int]$_.Exception.Response.StatusCode -ne 404){throw}
}
$configurationText=& $binary serve status --json
if($LASTEXITCODE -ne 0){throw 'Cannot inspect existing Tailscale routes.'}
$configuration=$configurationText | ConvertFrom-Json
# Funnel publishes all routes on its port. Never expose an existing unrelated route.
if($configuration.Web -and @($configuration.Web.PSObject.Properties).Count -gt 0){
    throw 'Existing Tailscale web routes found. Review them before publishing; no changes were made.'
}
& $binary funnel --bg --https=443 $base
if($LASTEXITCODE -ne 0){throw 'Funnel setup not complete. Follow the account approval URL shown by Tailscale.'}
& $binary funnel status
Write-Host 'Use the displayed HTTPS hostname followed by /api/ingest.'
Write-Host 'PFS and gateway must stay running. Device or tailnet renaming can change the hostname.'
