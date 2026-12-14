param([ValidateRange(1024,65535)][int]$Port=8082)
$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.Net.Http
$client=[System.Net.Http.HttpClient]::new()
$client.Timeout=[TimeSpan]::FromSeconds(10)
function Assert-Status([string]$Method,[string]$Path,[int]$Expected,[string]$Body='',[string]$Token='',[string]$Type='application/json') {
    $request=[System.Net.Http.HttpRequestMessage]::new([System.Net.Http.HttpMethod]::new($Method),"http://127.0.0.1:$Port$Path")
    try {
        if($Token){$request.Headers.TryAddWithoutValidation('Authorization',"Bearer $Token") | Out-Null}
        if($Method -eq 'POST'){$request.Content=[System.Net.Http.StringContent]::new($Body,[Text.Encoding]::UTF8,$Type)}
        $response=$client.SendAsync($request).GetAwaiter().GetResult()
        try {
            if([int]$response.StatusCode -ne $Expected){throw "Expected $Expected for $Method $Path; received $([int]$response.StatusCode)"}
            if($Path -eq '/api/health'){
                $health=$response.Content.ReadAsStringAsync().GetAwaiter().GetResult() | ConvertFrom-Json
                if($health.status -ne 'UP'){throw 'PFS health is not UP.'}
            }
            Write-Host "PASS $Method $Path => $Expected"
        } finally {$response.Dispose()}
    } finally {$request.Dispose()}
}
try {
    Assert-Status GET /api/health 200
    Assert-Status GET / 404
    Assert-Status GET /api/transactions 404
    Assert-Status POST /api/auth/register 404 '{}'
    Assert-Status GET /api/ingest 404
    Assert-Status GET '/api/health?test=1' 404
    Assert-Status POST /api/ingest 401 '{}'
    Assert-Status POST /api/ingest 401 '{}' 'invalid-gateway-check-token'
    Assert-Status POST /api/ingest 415 '{}' 'invalid-gateway-check-token' 'text/plain'
    Assert-Status POST /api/ingest 413 ('x'*16385) 'invalid-gateway-check-token'
    Write-Host '10 checks passed. No valid token or financial data was sent. No ledger entry was created.'
} finally {$client.Dispose()}
