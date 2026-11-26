param(
  [string]$GatewayUrl = "http://192.168.160.128:8080",
  [Parameter(Mandatory = $true)][long]$ActivityId,
  [Parameter(Mandatory = $true)][string]$Token,
  [Parameter(Mandatory = $true)][long]$AddressId,
  [ValidateRange(1, 10000)][int]$Requests = 100,
  [ValidateRange(1, 200)][int]$Concurrency = 20
)

$ErrorActionPreference = "Stop"
$wallClock = [System.Diagnostics.Stopwatch]::StartNew()
$jobs = for ($i = 0; $i -lt $Requests; $i++) {
  Start-Job -ScriptBlock {
    param($BaseUrl, $Activity, $AuthToken, $DeliveryAddressId)
    Add-Type -AssemblyName System.Net.Http
    $requestId = [guid]::NewGuid().ToString()
    $timer = [System.Diagnostics.Stopwatch]::StartNew()
    try {
      $client = [System.Net.Http.HttpClient]::new()
      $request = [System.Net.Http.HttpRequestMessage]::new(
        [System.Net.Http.HttpMethod]::Post,
        "$BaseUrl/api/seckill/v1/activities/$Activity/reserve")
      [void]$request.Headers.TryAddWithoutValidation("Authorization", $AuthToken)
      $request.Content = [System.Net.Http.StringContent]::new(
        (@{ requestId = $requestId; addressId = $DeliveryAddressId } | ConvertTo-Json),
        [System.Text.Encoding]::UTF8,
        "application/json")
      $response = $client.SendAsync($request).GetAwaiter().GetResult()
      $text = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
      $body = $text | ConvertFrom-Json
      [pscustomobject]@{
        Code = [int]$body.code
        Message = [string]$body.msg
        HttpStatus = [int]$response.StatusCode
        ElapsedMs = $timer.Elapsed.TotalMilliseconds
      }
    } catch {
      [pscustomobject]@{
        Code = -1
        Message = $_.Exception.Message
        HttpStatus = 0
        ElapsedMs = $timer.Elapsed.TotalMilliseconds
      }
    } finally {
      if ($client) { $client.Dispose() }
    }
  } -ArgumentList $GatewayUrl, $ActivityId, $Token, $AddressId
}

$limit = [Math]::Max(1, $Concurrency)
for ($offset = 0; $offset -lt $jobs.Count; $offset += $limit) {
  $batch = $jobs[$offset..([Math]::Min($offset + $limit - 1, $jobs.Count - 1))]
  $batch | Wait-Job | Out-Null
}
$jobResults = @($jobs | Receive-Job)
$jobs | Remove-Job -Force
$wallClock.Stop()
$measuredSeconds = [Math]::Max($wallClock.Elapsed.TotalSeconds, 0.001)

$activity = Invoke-RestMethod `
  -Method Get `
  -Uri "$GatewayUrl/api/seckill/v1/activities/$ActivityId" `
  -Headers @{ Authorization = $Token }

$success = @($jobResults | Where-Object { $_.Code -eq 200 }).Count
$limited = @($jobResults | Where-Object { $_.Message -match "\u9650\u8d2d|limit" }).Count
$soldOut = @($jobResults | Where-Object {
  $_.Message -match "\u62a2\u7a7a|\u5e93\u5b58|sold"
}).Count
$failed = @($jobResults | Where-Object {
  $_.Code -ne 200 -and $_.Message -notmatch "\u9650\u8d2d|limit|\u62a2\u7a7a|\u5e93\u5b58|sold"
}).Count

[pscustomobject]@{
  gateway = $GatewayUrl
  activityId = $ActivityId
  requests = $Requests
  concurrency = $Concurrency
  success = $success
  perUserLimited = $limited
  soldOutOrStockRejected = $soldOut
  otherFailures = $failed
  failureSamples = (($jobResults | Where-Object { $_.Code -ne 200 } |
    Select-Object -First 3 -ExpandProperty Message) -join " | ")
  measuredRequestsPerSecond = [Math]::Round($success / $measuredSeconds, 2)
  p50LatencyMs = [Math]::Round(($jobResults.ElapsedMs | Sort-Object)[[Math]::Floor($Requests / 2)], 2)
  finalAvailableStock = $activity.data.available_stock
} | Format-List
