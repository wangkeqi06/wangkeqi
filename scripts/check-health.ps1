param(
    [string]$HostName = "127.0.0.1"
)

$checks = @(
    @{ Name = "user"; Url = "http://${HostName}:8000/actuator/health" },
    @{ Name = "product"; Url = "http://${HostName}:8001/actuator/health" },
    @{ Name = "order"; Url = "http://${HostName}:8002/actuator/health" },
    @{ Name = "coupon"; Url = "http://${HostName}:9002/actuator/health" },
    @{ Name = "payment"; Url = "http://${HostName}:9003/actuator/health" },
    @{ Name = "seckill"; Url = "http://${HostName}:9004/actuator/health" },
    @{ Name = "ai"; Url = "http://${HostName}:9005/actuator/health" },
    @{ Name = "gateway"; Url = "http://${HostName}:8080/actuator/health" },
    @{ Name = "frontend"; Url = "http://${HostName}:8080/" },
    @{ Name = "catalog-api"; Url = "http://${HostName}:8080/api/product/v1/list?pageNum=1&pageSize=1" }
)

$failed = 0
foreach ($check in $checks) {
    try {
        $response = Invoke-WebRequest -UseBasicParsing -Uri $check.Url -TimeoutSec 10
        [pscustomobject]@{ Service = $check.Name; Status = $response.StatusCode; Result = "UP" }
    } catch {
        $failed++
        [pscustomobject]@{ Service = $check.Name; Status = "ERROR"; Result = $_.Exception.Message }
    }
}

if ($failed -gt 0) {
    exit 1
}
