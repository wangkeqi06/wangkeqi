param(
  [switch]$Build
)

# 麒麟商城 一键启动（唯一的启动入口）
#   pwsh -File .\scripts\run-all.ps1           直接启动（jar 已存在时）
#   pwsh -File .\scripts\run-all.ps1 -Build    先构建后端（前端缺 dist 时会自动 npm ci + build）再启动

$ErrorActionPreference = 'Continue'
# 脚本位于 scripts/ 目录，仓库根是其上一级
$repo = Split-Path -Parent $PSScriptRoot
$logDir = Join-Path $repo '_logs'
New-Item -ItemType Directory -Path $logDir -Force | Out-Null

# 与 IDEA 一致：先 config/.env，再 config/ide.override.env 覆盖
foreach ($f in @((Join-Path $repo 'config\.env'), (Join-Path $repo 'config\ide.override.env'))) {
  if (-not (Test-Path $f)) { continue }
  Get-Content -LiteralPath $f -Encoding UTF8 | ForEach-Object {
    $line = $_.Trim()
    if ($line -and -not $line.StartsWith('#') -and $line.Contains('=')) {
      $i = $line.IndexOf('=')
      $k = $line.Substring(0, $i).Trim()
      $v = $line.Substring($i + 1).Trim()
      [System.Environment]::SetEnvironmentVariable($k, $v, 'Process')
    }
  }
}

$java = 'C:\Develop\Tools\jdk-17\bin\java.exe'
$common = @('-Dfile.encoding=UTF-8', '-XX:+UseG1GC', '-Xms128m', '-Xmx384m', '-XX:MaxMetaspaceSize=192m')

$services = @(
  @{ n = 'user';    p = 8000 },
  @{ n = 'product'; p = 8001 },
  @{ n = 'order';   p = 8002 },
  @{ n = 'coupon';  p = 9002 },
  @{ n = 'payment'; p = 9003 },
  @{ n = 'seckill'; p = 9004 },
  @{ n = 'ai';      p = 9005 }
)

# 先停掉占用端口的旧进程：一是保证重复执行不会启动两份，
# 二是 Windows 上运行中的 jar 被占用，repackage 会因无法重命名而构建失败，
# 所以必须在 -Build 之前就停。
foreach ($s in $services + @(@{ n = 'gateway'; p = 8080 })) {
  Get-NetTCPConnection -LocalPort $s.p -State Listen -ErrorAction SilentlyContinue |
    Select-Object -ExpandProperty OwningProcess -Unique |
    ForEach-Object { Stop-Process -Id $_ -Force -ErrorAction SilentlyContinue }
}
Start-Sleep -Seconds 2

if ($Build) {
  Write-Host '=== 构建后端 ==='
  Push-Location $repo
  & mvn -q -o -DskipTests package
  if ($LASTEXITCODE -ne 0) { Pop-Location; throw '后端构建失败' }
  Pop-Location
  if (-not (Test-Path (Join-Path $repo 'frontend\dist\index.html'))) {
    Write-Host '=== 构建前端 ==='
    Push-Location (Join-Path $repo 'frontend')
    if (-not (Test-Path 'node_modules')) { & npm ci --no-audit --no-fund }
    & npm run build
    if ($LASTEXITCODE -ne 0) { Pop-Location; throw '前端构建失败' }
    Pop-Location
  }
}

foreach ($s in $services) {
  $jar = Join-Path $repo "$($s.n)\target\$($s.n)-0.0.1-SNAPSHOT.jar"
  if (-not (Test-Path $jar)) { Write-Host "缺少 $jar（先执行 -Build）"; continue }
  $p = Start-Process -FilePath $java -ArgumentList ($common + @('-jar', $jar)) `
       -WorkingDirectory $repo -RedirectStandardOutput (Join-Path $logDir "$($s.n).log") `
       -RedirectStandardError (Join-Path $logDir "$($s.n).err.log") `
       -PassThru -WindowStyle Hidden
  Write-Host ("{0,-8} port={1} pid={2}" -f $s.n, $s.p, $p.Id)
  Start-Sleep -Seconds 2
}

Write-Host '等待业务服务就绪...'
$deadline = (Get-Date).AddSeconds(180)
foreach ($s in $services) {
  while ((Get-Date) -lt $deadline) {
    if (Test-NetConnection -ComputerName 127.0.0.1 -Port $s.p -InformationLevel Quiet -WarningAction SilentlyContinue) {
      Write-Host ("{0} :{1} 已监听" -f $s.n, $s.p); break
    }
    Start-Sleep -Seconds 3
  }
}

$gw = Start-Process -FilePath $java -ArgumentList ($common + @('-jar', (Join-Path $repo 'gateway\target\gateway-0.0.1-SNAPSHOT.jar'))) `
      -WorkingDirectory $repo -RedirectStandardOutput (Join-Path $logDir 'gateway.log') `
      -RedirectStandardError (Join-Path $logDir 'gateway.err.log') `
      -PassThru -WindowStyle Hidden
Write-Host "gateway  port=8080 pid=$($gw.Id)"

Write-Host '等待网关就绪...'
$gwDeadline = (Get-Date).AddSeconds(60)
while ((Get-Date) -lt $gwDeadline) {
  if (Test-NetConnection -ComputerName 127.0.0.1 -Port 8080 -InformationLevel Quiet -WarningAction SilentlyContinue) { break }
  Start-Sleep -Seconds 2
}

Write-Host ''
Write-Host '=== 健康检查 ==='
foreach ($s in $services + @(@{ n = 'gateway'; p = 8080 })) {
  try {
    $st = (Invoke-RestMethod "http://127.0.0.1:$($s.p)/actuator/health" -TimeoutSec 10).status
  } catch { $st = 'DOWN' }
  Write-Host ("  {0,-8} :{1}  {2}" -f $s.n, $s.p, $st)
}
Write-Host '前端: http://127.0.0.1:8080/'