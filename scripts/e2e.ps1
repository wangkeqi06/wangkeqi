# 商城全功能回归：真实接口 + 真实中间件，不 mock 业务。
# 用法： pwsh -NoProfile -File .\scripts\e2e.ps1
$ErrorActionPreference = 'Continue'
# 脚本位于 scripts/ 目录，仓库根是其上一级
$repo = Split-Path -Parent $PSScriptRoot
$G = 'http://127.0.0.1:8080'

# 管理员口令来自 config/.env（交付版本已轮换为强口令），不要在脚本里写死。
$envFile = Join-Path $repo 'config/.env'
if (Test-Path $envFile) {
  foreach ($line in Get-Content $envFile) {
    if ($line -match '^\s*([A-Z][A-Z0-9_]*)\s*=(.*)$') {
      $name = $matches[1]; $value = $matches[2].Trim()
      if (($value.StartsWith('"') -and $value.EndsWith('"')) -or ($value.StartsWith("'") -and $value.EndsWith("'"))) {
        $value = $value.Substring(1, $value.Length - 2)
      }
      if ($null -eq [Environment]::GetEnvironmentVariable($name)) {
        [Environment]::SetEnvironmentVariable($name, $value, 'Process')
      }
    }
  }
}
$script:pass = 0; $script:fail = 0
$failList = @()

function Check {
  param([string]$Name, [scriptblock]$Action)
  try {
    $result = & $Action
    if ($result -eq $false) { throw '断言失败' }
    $script:pass++
    "  [OK]   $Name"
  } catch {
    $script:fail++
    $msg = $_.Exception.Message
    if ($_.ErrorDetails -and $_.ErrorDetails.Message) { $msg = $_.ErrorDetails.Message }
    $msg = ($msg -replace '\s+', ' ')
    $script:failList += "$Name :: $($msg.Substring(0, [Math]::Min(150, $msg.Length)))"
    "  [FAIL] $Name :: $($msg.Substring(0, [Math]::Min(110, $msg.Length)))"
  }
}

function Api {
  param($Method, $Path, $Headers = @{}, $Body = $null)
  $p = @{ Uri = "$G/api$Path"; Method = $Method; Headers = $Headers; TimeoutSec = 40 }
  if ($Body) { $p.ContentType = 'application/json'; $p.Body = $Body }
  Invoke-RestMethod @p
}

function Login($mail, $pwd) {
  (Api Post '/user/v1/login' @{} (@{ mail = $mail; pwd = $pwd } | ConvertTo-Json)).data
}

'=== 0. 登录 ==='
$tk = Login $env:SHOP_ADMIN_EMAIL $env:SHOP_ADMIN_PASSWORD
$H = @{ Authorization = $tk }
"  token 长度 $($tk.Length)"
Check '管理员登录' { if (-not $tk) { throw 'token 为空' } $true }

'=== 0.5 选一个库存充足的在售商品（不写死 SKU，避免被历次回归消耗光）==='
$candidates = (Api Get '/product/v1/list?pageNum=1&pageSize=50&inStock=true&sort=price_asc').data.records
$buy = $candidates | Where-Object { $_.stock -ge 5 } | Select-Object -First 1
if (-not $buy) { throw '没有库存 ≥5 的在售商品，无法继续回归（请先补货）' }
$buyDetail = (Api Get "/product/v1/detail/$($buy.id)").data
$buySku = $buyDetail.skus | Where-Object { $_.stock -ge 5 } | Select-Object -First 1
if (-not $buySku) { throw "商品 $($buy.id) 没有库存 ≥5 的 SKU" }
"  下单商品 $($buy.name) / SKU $($buySku.id) / 库存 $($buySku.stock)"

'=== 1. 商品与目录 ==='
Check '商品列表' { (Api Get '/product/v1/list?pageNum=1&pageSize=5').data.records.Count -gt 0 }
Check '商品分页（带登录）' { (Api Get '/product/v1/page?pageNum=1&pageSize=5' $H).data.records.Count -gt 0 }
Check '商品详情' { (Api Get '/product/v1/detail/2').data.name.Length -gt 0 }
Check '分类树' { (Api Get '/product/v1/category/tree').data.Count -gt 0 }
Check '品牌列表' { (Api Get '/product/v1/brands').data.Count -gt 0 }
Check '商品评价' { $null -ne (Api Get '/product/v1/reviews/product/2').data }
Check '浏览历史' { $null -ne (Api Get '/product/v1/history' $H).data }
Check '收藏列表' { $null -ne (Api Get '/product/v1/favorites' $H).data }
Check '收藏/取消收藏' {
  $r1 = Api Post '/product/v1/favorites/2' $H
  $r2 = Api Post '/product/v1/favorites/2' $H
  $r1.code -eq 200 -and $r2.code -eq 200
}

'=== 2. 购物车（增改删清）==='
# 先清空，保证后面 items[0] 就是本次加购的条目
Api Delete '/product/v1/cart/clear' $H | Out-Null
Check '加购' { (Api Post "/product/v1/cart/add?productId=$($buy.id)&num=1" $H).code -eq 200 }
Check '购物车列表' { (Api Get '/product/v1/cart/list' $H).data.items.Count -gt 0 }
Check '角标计数' { $null -ne (Api Get '/product/v1/cart/count' $H).data }
$itemKey = (Api Get '/product/v1/cart/list' $H).data.items[0].itemKey
Check '改数量（PUT /num）' { (Api Put "/product/v1/cart/num?itemKey=$itemKey&num=2" $H).code -eq 200 }
Check '取消勾选（PUT /checked）' { (Api Put "/product/v1/cart/checked?itemKey=$itemKey&checked=false" $H).code -eq 200 }
Check '全选（PUT /checked/all）' { (Api Put '/product/v1/cart/checked/all?checked=true' $H).code -eq 200 }
Check '校验数量已生效' { [int](Api Get '/product/v1/cart/list' $H).data.items[0].num -eq 2 }
Check '删除单项（DELETE /remove）' {
  (Api Delete "/product/v1/cart/remove?itemKey=$itemKey" $H).code -eq 200
  (Api Get '/product/v1/cart/list' $H).data.items.Count -eq 0
}
Check '重新加购用于下单' { (Api Post "/product/v1/cart/add?productId=$($buy.id)&num=1" $H).code -eq 200 }

'=== 3. 地址 ==='
Check '地址列表' { (Api Get '/user/v1/address/list' $H).data.Count -gt 0 }
Check '新增地址' {
  $b = @{ receiveName = '回归测试'; phone = '13900139000'; province = '黑龙江省'; city = '大庆市'; region = '萨尔图区'; detailAddress = '回归路 9 号'; defaultStatus = 0 } | ConvertTo-Json
  (Api Post '/user/v1/address/add' $H $b).code -eq 200
}
$addrId = (Api Get '/user/v1/address/list' $H).data[0].id

'=== 4. 优惠券（建模板 → 发布 → 领取 → 限领校验）==='
$newCouponId = $null
Check '后台新建优惠券模板' {
  $b = @{
    name = ("回归券 " + (Get-Date -Format 'HHmmss')); type = 'FULL_REDUCTION'
    thresholdAmount = 100; discountAmount = 10; scopeType = 'ALL'
    startTime = (Get-Date).ToString('yyyy-MM-ddTHH:mm:ss')
    endTime = (Get-Date).AddDays(7).ToString('yyyy-MM-ddTHH:mm:ss')
    totalQuantity = 20; perUserLimit = 1
  } | ConvertTo-Json
  $r = Api Post '/coupon/v1/admin/create' $H $b
  $script:newCouponId = $r.data
  $r.code -eq 200
}
Check '模板发布后才可见（PUT /publish）' {
  (Api Put "/coupon/v1/admin/$script:newCouponId/publish?enabled=true" $H).code -eq 200
}
$center = (Api Get '/coupon/v1/center' $H).data
Check '领券中心出现可领券' { $center.Count -gt 0 }
# 用刚建的那张券，避免拿到历史上已领过的
$couponId = [int]$script:newCouponId
Check '领取优惠券' { (Api Post "/coupon/v1/claim/$couponId" $H).code -eq 200 }
Check '我的优惠券有记录' { (Api Get '/coupon/v1/mine' $H).data.Count -gt 0 }
Check '重复领取被拒（限领 1）' {
  # 业务错误也走 HTTP 200，code 放在 body 里，所以要判 code
  $r = Api Post "/coupon/v1/claim/$couponId" $H
  $r.code -ne 200 -and $r.msg -match '限领'
}

'=== 5. 下单 → 支付 → 发货 → 物流 → 售后 ==='
$tradeNo = "E2E-" + (Get-Date -Format 'yyyyMMddHHmmssfff')
$order = Api Post '/order/v1/create' $H (@{ tradeNo = $tradeNo; addressId = $addrId; remark = '全功能回归'; items = @(@{ productId = $buy.id; skuId = $buySku.id; num = 1 }) } | ConvertTo-Json -Depth 5)
$orderNo = $order.data.orderNo
"  订单号 $orderNo / 金额 $($order.data.payAmount)"
Check '创建订单' { $order.code -eq 200 -and $orderNo }
Check '订单详情' { (Api Get "/order/v1/detail/$orderNo" $H).data.orderNo -eq $orderNo }
Check '订单列表' { (Api Get '/order/v1/list?pageNum=1&pageSize=5' $H).data.records.Count -gt 0 }

$payNo = (Api Post "/order/v1/pay/$orderNo`?channel=mock" $H).data.payNo
Check '发起支付生成支付单' { if (-not $payNo) { throw 'payNo 为空' } $true }
Check '支付单可查' { (Api Get "/payment/v1/$payNo" $H).data.payNo -eq $payNo }
Check '模拟支付成功' { (Api Post "/payment/v1/pay/$payNo" $H).code -eq 200 }
Start-Sleep -Seconds 2
Check '订单状态=已支付' { [int](Api Get "/order/v1/detail/$orderNo" $H).data.status -eq 1 }

Check '后台发货（PUT /admin/ship）' {
  $b = @{ orderNo = $orderNo; shippingCompany = 'SF'; trackingNo = 'SF' + (Get-Date -Format 'HHmmss') } | ConvertTo-Json
  (Api Put '/order/v1/admin/ship' $H $b).code -eq 200
}
Start-Sleep -Seconds 2
$st = [int](Api Get "/order/v1/detail/$orderNo" $H).data.status
"  发货后状态 $st（4=已发货）"
Check '订单状态=已发货' { $st -eq 4 }
Check '写入物流轨迹' {
  $b = @{ orderNo = $orderNo; description = '已到达大庆分拨中心'; location = '大庆' } | ConvertTo-Json
  (Api Post '/order/v1/admin/logistics/events' $H $b).code -eq 200
}
Check '物流轨迹可查' { (Api Get "/order/v1/logistics/$orderNo" $H).code -eq 200 }
Check '订单消息通知' { $null -ne (Api Get '/order/v1/notifications' $H).data }

$orderItemId = (Api Get "/order/v1/detail/$orderNo" $H).data.items[0].id
Check '已发货订单只能走退货退款（业务校验）' {
  $bad = @{
    requestId = "ASbad-" + (Get-Date -Format 'HHmmssfff'); orderNo = $orderNo
    type = 'REFUND'; reason = 'x'; refundAmount = 1
    items = @(@{ orderItemId = $orderItemId; quantity = 1 })
  } | ConvertTo-Json -Depth 5
  $r = Api Post '/order/v1/after-sales' $H $bad
  $r.code -ne 200 -and $r.msg -match '退货退款'
}
Check '申请退货退款' {
  $b = @{
    requestId = "AS-" + (Get-Date -Format 'HHmmssfff'); orderNo = $orderNo; type = 'RETURN'
    reason = '回归测试'; description = '自动化回归'; refundAmount = 1
    items = @(@{ orderItemId = $orderItemId; quantity = 1 })
  } | ConvertTo-Json -Depth 5
  (Api Post '/order/v1/after-sales' $H $b).code -eq 200
}
Check '我的售后列表' { (Api Get '/order/v1/after-sales' $H).data.Count -gt 0 }
Check '后台售后列表' { $null -ne (Api Get '/order/v1/admin/after-sales?page=1&size=5' $H).data }

'=== 6. 秒杀（新用户，走 RabbitMQ 异步建单）==='
$mail = "reg" + (Get-Date -Format 'HHmmss') + "@qq.com"
Check '注册新用户（图形验证码 + 邮箱验证码）' {
  # 开发环境 mail.mock=true：图形码回显在响应头，邮箱码回显在 data.mockCode
  $cap = Invoke-WebRequest -Uri "$G/api/user/v1/captcha" -UseBasicParsing -SessionVariable sess
  [string]$capCode = @($cap.Headers['X-Captcha-Code'])[0]
  if (-not $capCode) { throw '未拿到图形验证码（mail.mock 未开启？）' }
  $ec = Invoke-RestMethod -Uri "$G/api/user/v1/email-code" -Method Post -WebSession $sess `
        -ContentType 'application/json' -Body (@{ mail = $mail; scene = 'REGISTER'; captchaCode = $capCode } | ConvertTo-Json)
  $vc = $ec.data.mockCode
  if (-not $vc) { throw "邮箱验证码未返回: $($ec.msg)" }
  $b = @{ name = '秒杀测试号'; mail = $mail; pwd = '12345678'; verificationCode = $vc } | ConvertTo-Json
  (Api Post '/user/v1/register' @{} $b).code -eq 200
}
$tk2 = Login $mail '12345678'
$H2 = @{ Authorization = $tk2 }
Check '新用户登录' { if (-not $tk2) { throw 'token 为空' } $true }
Check '新用户建收货地址' {
  $b = @{ receiveName = '秒杀测试'; phone = '13700137000'; province = '黑龙江省'; city = '大庆市'; region = '萨尔图区'; detailAddress = '秒杀路 1 号'; defaultStatus = 1 } | ConvertTo-Json
  (Api Post '/user/v1/address/add' $H2 $b).code -eq 200
}
$addrId2 = (Api Get '/user/v1/address/list' $H2).data[0].id
Check '秒杀活动列表' { (Api Get '/seckill/v1/activities' $H2).data.Count -gt 0 }
Check '秒杀活动详情' { (Api Get '/seckill/v1/activities/1' $H2).data.id -eq 1 }
$stockBefore = [int](Api Get '/seckill/v1/activities/1' $H2).data.available_stock
"  秒杀预约前可用库存 $stockBefore"
$rid = "E2E-SK-" + (Get-Date -Format 'HHmmssfff')
$res = Api Post '/seckill/v1/activities/1/reserve' $H2 (@{ requestId = $rid; addressId = $addrId2 } | ConvertTo-Json)
"  预约响应 status=$($res.data.status) remaining=$($res.data.remaining) msg=$($res.data.message)"
Check '秒杀预约成功' { $res.code -eq 200 }
$skOrder = $null
for ($i = 0; $i -lt 12; $i++) {
  Start-Sleep -Milliseconds 800
  $s = Api Get "/seckill/v1/requests/$rid" $H2
  if ([int]$s.data.status -eq 1) { $skOrder = $s.data.orderNo; break }
  if ([int]$s.data.status -eq 2) { throw "秒杀失败: $($s.data.errorMessage)" }
}
Check '异步建单成功（RabbitMQ 消费）' { if (-not $skOrder) { throw '未在 10 秒内建单' } $true }
"  秒杀订单 $skOrder"
Check '秒杀订单可查' { (Api Get "/order/v1/detail/$skOrder" $H2).data.orderNo -eq $skOrder }
Check '秒杀库存已扣减' { [int](Api Get '/seckill/v1/activities/1' $H2).data.available_stock -lt $stockBefore }

'=== 7. AI 导购（ollama 本地模型）==='
Check 'AI 会话列表' { $null -ne (Api Get '/ai/v1/conversations' $H).data }
Check 'AI 新建会话' { (Api Post '/ai/v1/conversations' $H (@{ title = '回归会话' } | ConvertTo-Json)).code -eq 200 }
$convId = (Api Get '/ai/v1/conversations' $H).data[0].id
Check 'AI 会话消息' { $null -ne (Api Get "/ai/v1/conversations/$convId/messages" $H).data }
Check 'AI 后台统计' { $null -ne (Api Get '/ai/v1/admin/stats' $H).data }
Check 'AI 对话 SSE 流式返回' {
  $b = @{ conversationId = $convId; message = '推荐一款打游戏的笔记本' } | ConvertTo-Json
  $r = Invoke-WebRequest -Uri "$G/api/ai/v1/chat" -Method Post -Headers $H -ContentType 'application/json' -Body $b -TimeoutSec 120 -UseBasicParsing
  $r.StatusCode -eq 200 -and $r.Content.Length -gt 0
}

'=== 8. 后台管理 ==='
Check '后台用户列表' { (Api Get '/user/v1/admin/users?pageNum=1&pageSize=5' $H).data.Count -gt 0 }
Check '后台订单分页' { (Api Get '/order/v1/admin/page?page=1&size=5' $H).data.records.Count -gt 0 }
Check '后台订单统计' { $null -ne (Api Get '/order/v1/admin/stats' $H).data }
Check '后台优惠券模板' { (Api Get '/coupon/v1/admin/templates?pageNum=1&pageSize=5' $H).data.Count -gt 0 }
Check '后台低库存预警' { $null -ne (Api Get '/product/v1/admin/low-stock' $H).data }
Check '用户积分' { $null -ne (Api Get '/user/v1/points' $H).data }

'=== 9. 前端（Vue SPA）==='
Check '首页返回 SPA 容器' {
  $r = Invoke-WebRequest -Uri "$G/" -UseBasicParsing -TimeoutSec 15
  $r.StatusCode -eq 200 -and $r.Content -match 'id="app"'
}
$assets = [regex]::Matches((Invoke-WebRequest -Uri "$G/" -UseBasicParsing).Content, '/assets/[A-Za-z0-9._-]+\.(js|css)')
"  入口资源 $($assets.Count) 个"
Check '入口 JS 可加载' {
  $js = ($assets | Where-Object { $_.Value -like '*.js' } | Select-Object -First 1).Value
  (Invoke-WebRequest -Uri "$G$js" -UseBasicParsing -TimeoutSec 15).StatusCode -eq 200
}
Check '入口 CSS 可加载' {
  $css = ($assets | Where-Object { $_.Value -like '*.css' } | Select-Object -First 1).Value
  (Invoke-WebRequest -Uri "$G$css" -UseBasicParsing -TimeoutSec 15).StatusCode -eq 200
}

'=== 10. 支付宝渠道（沙箱收银台 + 状态一致性）==='
$aliOrder = (Api Post '/order/v1/create' $H (@{ tradeNo = "ALI" + (Get-Date -Format 'HHmmssfff'); addressId = $addrId; items = @(@{ productId = $buy.id; skuId = $buySku.id; num = 1 }) } | ConvertTo-Json -Depth 5)).data.orderNo
$aliPay = Api Post "/order/v1/pay/$aliOrder`?channel=alipay" $H $null
Check '支付宝下单返回收银台表单' {
  $aliPay.code -eq 200 -and $aliPay.data.channel -eq 'ALIPAY' -and $aliPay.data.payHtml -match 'alipay.trade.page.pay'
}
Check '收银台表单调的是沙箱网关' { $aliPay.data.payHtml -match 'openapi-sandbox\.dl\.alipaydev\.com' }
Check '支付宝支付单不能走 Mock 确认' {
  $x = Api Post "/payment/v1/pay/$($aliPay.data.payNo)" $H $null
  $x.code -eq 400
}
Check '支付宝支付单可主动查询且状态不被回滚' {
  $token = (Select-String -Path (Join-Path $repo 'config\.env') -Pattern '^INTERNAL_TOKEN=').Line.Split('=')[1]
  $ih = @{ 'X-Internal-Token' = $token }
  $qUrl = 'http://127.0.0.1:9003/api/payment/v1/internal/query/' + $aliPay.data.payNo
  $q1 = Invoke-RestMethod -Uri $qUrl -Method Post -Headers $ih
  $q2 = Invoke-RestMethod -Uri $qUrl -Method Post -Headers $ih
  # 未支付单两次查询后仍是 0，若被回滚/乱写则 status 会变
  [int]$q2.data.localStatus -eq 0
}
# 收尾：取消这笔未支付的支付宝订单，释放预占库存，避免多次回归把库存耗光
Api Put "/order/v1/cancel/$aliOrder" $H $null | Out-Null

''
"通过 $script:pass   失败 $script:fail"
if ($failList.Count) { '失败明细:'; $failList | ForEach-Object { " - $_" } }
if ($script:fail -gt 0) { exit 1 }