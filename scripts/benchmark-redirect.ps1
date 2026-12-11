param(
    [string]$BaseUrl = "http://localhost:8080",
    [int]$Iterations = 200,
    [string]$TargetUrl = "https://example.com/products/electronics"
)

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Net.Http

Write-Host "Creating short URL against $BaseUrl..."
$createBody = @{ originalUrl = $TargetUrl } | ConvertTo-Json
$created = Invoke-RestMethod -Uri "$BaseUrl/api/v1/urls" -Method Post -ContentType "application/json" -Body $createBody
$shortCode = $created.shortCode
$redirectUrl = "$BaseUrl/$shortCode"
Write-Host "Created shortCode: $shortCode ($redirectUrl)"

$handler = [System.Net.Http.HttpClientHandler]::new()
$handler.AllowAutoRedirect = $false
$client = [System.Net.Http.HttpClient]::new($handler)

try {
    # Warm-up request (populates Redis on first lookup when caching is enabled)
    $warmup = $client.GetAsync($redirectUrl).GetAwaiter().GetResult()
    if ([int]$warmup.StatusCode -ne 302) {
        throw "Expected HTTP 302 on warm-up, got $([int]$warmup.StatusCode)"
    }

    $latenciesMs = [System.Collections.Generic.List[double]]::new($Iterations)
    $sw = [System.Diagnostics.Stopwatch]::new()

    for ($i = 0; $i -lt $Iterations; $i++) {
        $sw.Restart()
        $resp = $client.GetAsync($redirectUrl).GetAwaiter().GetResult()
        $sw.Stop()

        if ([int]$resp.StatusCode -ne 302) {
            throw "Expected HTTP 302 on iteration $i, got $([int]$resp.StatusCode)"
        }
        $latenciesMs.Add($sw.Elapsed.TotalMilliseconds)
    }

    $sorted = $latenciesMs | Sort-Object
    $avg = ($sorted | Measure-Object -Average).Average
    $p50 = $sorted[[math]::Floor(($Iterations - 1) * 0.50)]
    $p95 = $sorted[[math]::Floor(($Iterations - 1) * 0.95)]
    $p99 = $sorted[[math]::Floor(($Iterations - 1) * 0.99)]

    Write-Host ""
    Write-Host "Benchmark Results ($Iterations GET /$shortCode requests):"
    Write-Host ("  Min : {0:N2} ms" -f $sorted[0])
    Write-Host ("  Avg : {0:N2} ms" -f $avg)
    Write-Host ("  p50 : {0:N2} ms" -f $p50)
    Write-Host ("  p95 : {0:N2} ms" -f $p95)
    Write-Host ("  p99 : {0:N2} ms" -f $p99)
    Write-Host ("  Max : {0:N2} ms" -f $sorted[$Iterations - 1])
}
finally {
    $client.Dispose()
    $handler.Dispose()
}
