param(
  [string]$Gateway = "http://127.0.0.1:8080"
)

$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $PSScriptRoot
$envFile = Join-Path $Root "config/.env"
foreach ($line in Get-Content $envFile) {
  if ($line -match '^\s*([A-Z][A-Z0-9_]*)\s*=(.*)$') {
    $name = $matches[1]
    $value = $matches[2].Trim()
    if (($value.StartsWith('"') -and $value.EndsWith('"')) -or
        ($value.StartsWith("'") -and $value.EndsWith("'"))) {
      $value = $value.Substring(1, $value.Length - 2)
    }
    if ($null -eq [Environment]::GetEnvironmentVariable($name)) {
      [Environment]::SetEnvironmentVariable($name, $value, "Process")
    }
  }
}

function Api {
  param(
    [ValidateSet("GET", "POST", "PUT", "DELETE")][string]$Method,
    [string]$Path,
    $Body = $null,
    [string]$Token = "",
    $WebSession = $null
  )
  $headers = @{}
  if ($Token) { $headers.Authorization = $Token }
  $request = @{
    Method = $Method
    Uri = "$Gateway/api$Path"
    Headers = $headers
  }
  if ($null -ne $Body) {
    $request.ContentType = "application/json"
    $request.Body = $Body | ConvertTo-Json -Depth 10
  }
  if ($null -ne $WebSession) {
    $request.WebSession = $WebSession
  }
  try {
    $payload = Invoke-RestMethod @request
  } catch {
    throw "$Method $Path failed: $($_.Exception.Message) $($_.ErrorDetails.Message)"
  }
  if ($payload.code -ne 200) {
    throw "$Method $Path failed: code=$($payload.code), msg=$($payload.msg)"
  }
  return $payload.data
}

function Wait-OrderStatus {
  param([string]$Token, [string]$OrderNo, [int]$Expected)
  for ($i = 0; $i -lt 30; $i++) {
    $order = Api GET "/order/v1/detail/$OrderNo" $null $Token
    if ($order.status -eq $Expected) { return $order }
    Start-Sleep -Milliseconds 500
  }
  throw "Order $OrderNo did not reach status $Expected"
}

function Product-Stock {
  param([long]$ProductId, [long]$SkuId)
  $detail = Api GET "/product/v1/detail/$ProductId"
  return [int](($detail.skus | Where-Object id -eq $SkuId).stock)
}

function Create-Order {
  param(
    [string]$Token,
    [long]$AddressId,
    [long]$ProductId,
    [long]$SkuId,
    $CouponRecordId = $null,
    [int]$PointsUsed = 0
  )
  return Api POST "/order/v1/create" @{
    tradeNo = [guid]::NewGuid().ToString()
    addressId = $AddressId
    couponRecordId = $CouponRecordId
    pointsUsed = $PointsUsed
    remark = "automated acceptance"
    items = @(@{ productId = $ProductId; skuId = $SkuId; num = 1 })
  } $Token
}

function Pay-Order {
  param([string]$Token, [string]$OrderNo)
  $payment = Api POST "/order/v1/pay/$OrderNo`?channel=MOCK" $null $Token
  Api POST "/payment/v1/pay/$($payment.payNo)" $null $Token | Out-Null
  return Wait-OrderStatus $Token $OrderNo 1
}

function Apply-AfterSale {
  param(
    [string]$Token,
    [string]$OrderNo,
    [string]$Type,
    [decimal]$Amount,
    $Items = @()
  )
  return Api POST "/order/v1/after-sales" @{
    requestId = [guid]::NewGuid().ToString()
    orderNo = $OrderNo
    type = $Type
    reason = "automated acceptance"
    description = "verify refund state machine and inventory"
    refundAmount = $Amount
    items = $Items
  } $Token
}

$suffix = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
$mail = "acceptance$suffix@qq.com"
$password = "Acceptance123!"
$captchaResponse = Invoke-WebRequest `
  -Uri "$Gateway/api/user/v1/captcha" `
  -UseBasicParsing `
  -SessionVariable session
$captcha = [string]$captchaResponse.Headers["X-Captcha-Code"]
$emailCode = Api POST "/user/v1/email-code" @{
  mail = $mail
  scene = "REGISTER"
  captchaCode = $captcha
} "" $session
Api POST "/user/v1/register" @{
  name = "Acceptance User"
  mail = $mail
  pwd = $password
  verificationCode = $emailCode.mockCode
} | Out-Null
$customerToken = Api POST "/user/v1/login" @{ mail = $mail; pwd = $password }
$adminToken = Api POST "/user/v1/login" @{
  mail = $env:SHOP_ADMIN_EMAIL
  pwd = $env:SHOP_ADMIN_PASSWORD
}

$addressId = Api POST "/user/v1/address/add" @{
  receiveName = "Acceptance User"
  phone = "13700137000"
  province = "Jiangsu"
  city = "Nanjing"
  region = "Gulou"
  detailAddress = "Automated acceptance address 100"
  defaultStatus = 1
} $customerToken
$page = Api GET "/product/v1/list?pageNum=1&pageSize=50&inStock=true&sort=price_asc"
$product = $page.records | Where-Object {
  $_.stock -ge 2 -and [decimal]$_.price -ge 10
} | Select-Object -First 1
if (-not $product) { throw "No product with enough stock for acceptance test" }
$detail = Api GET "/product/v1/detail/$($product.id)"
$sku = $detail.skus | Where-Object { $_.stock -ge 2 } | Select-Object -First 1
if (-not $sku) { throw "No SKU with enough stock for acceptance test" }

$couponId = Api POST "/coupon/v1/admin/create" @{
  name = "Category acceptance $suffix"
  type = "FULL_REDUCTION"
  thresholdAmount = 1
  discountAmount = 1
  discountRate = $null
  scopeType = "CATEGORY"
  categoryId = $detail.categoryId
  productIds = @()
  startTime = (Get-Date).AddMinutes(-1).ToString("yyyy-MM-ddTHH:mm:ss")
  endTime = (Get-Date).AddDays(1).ToString("yyyy-MM-ddTHH:mm:ss")
  totalQuantity = 10
  perUserLimit = 1
} $adminToken
Api PUT "/coupon/v1/admin/$couponId/publish?enabled=true" $null $adminToken | Out-Null
$couponRecordId = Api POST "/coupon/v1/claim/$couponId" $null $customerToken
$outsideProduct = $page.records | Where-Object {
  $_.categoryId -ne $detail.categoryId -and $_.stock -gt 0
} | Select-Object -First 1
$outsideCategoryRejected = $false
if ($outsideProduct) {
  try {
    Api POST "/coupon/v1/preview" @{
      couponRecordId = $couponRecordId
      orderAmount = [decimal]$outsideProduct.price
      productIds = @($outsideProduct.id)
      categoryIds = @($outsideProduct.categoryId)
    } $customerToken | Out-Null
  } catch {
    if ($_.Exception.Message -match "code=409") {
      $outsideCategoryRejected = $true
    } else {
      throw
    }
  }
  if (-not $outsideCategoryRejected) {
    throw "Expected category coupon to reject a product outside its category"
  }
}

Api POST "/product/v1/cart/add?productId=$($product.id)&skuId=$($sku.id)&num=1" $null $customerToken | Out-Null
$cartBefore = Api GET "/product/v1/cart/list" $null $customerToken
if (-not ($cartBefore.items | Where-Object { $_.productId -eq $product.id -and $_.skuId -eq $sku.id })) {
  throw "Expected purchased product to exist in cart before order creation"
}
$cartOrder = Create-Order $customerToken $addressId $product.id $sku.id
$cartAfter = Api GET "/product/v1/cart/list" $null $customerToken
if ($cartAfter.items | Where-Object { $_.productId -eq $product.id -and $_.skuId -eq $sku.id }) {
  throw "Expected purchased cart line to be removed after order creation"
}
Api PUT "/order/v1/cancel/$($cartOrder.orderNo)" $null $customerToken | Out-Null

$partialOrder = Create-Order $customerToken $addressId $product.id $sku.id $couponRecordId 0
$partialPaid = Pay-Order $customerToken $partialOrder.orderNo
$walletAfterPay = Api GET "/user/v1/points" $null $customerToken
$pointsOrder = Create-Order $customerToken $addressId $product.id $sku.id $null 10
$walletAfterDeduction = Api GET "/user/v1/points" $null $customerToken
if ([int]$walletAfterDeduction.balance -ne [int]$walletAfterPay.balance - 10) {
  throw "Expected 10 points to be deducted when creating the points order"
}
Api PUT "/order/v1/cancel/$($pointsOrder.orderNo)" $null $customerToken | Out-Null
$walletAfterCancel = Api GET "/user/v1/points" $null $customerToken
if ([int]$walletAfterCancel.balance -ne [int]$walletAfterPay.balance) {
  throw "Expected canceled order to restore deducted points"
}
$partialSale = Apply-AfterSale $customerToken $partialOrder.orderNo "REFUND" 1.00
Api PUT "/order/v1/admin/after-sales/$partialSale/audit?approved=true" $null $adminToken | Out-Null
Api PUT "/order/v1/admin/after-sales/$partialSale/refunded" $null $adminToken | Out-Null
Api PUT "/order/v1/admin/after-sales/$partialSale/refunded" $null $adminToken | Out-Null
$partialState = Api GET "/order/v1/detail/$($partialOrder.orderNo)" $null $customerToken
if ($partialState.status -ne 9) { throw "Expected PARTIALLY_REFUNDED(9), got $($partialState.status)" }
$remaining = [decimal]$partialPaid.payAmount - 1.00
$finalSale = Apply-AfterSale $customerToken $partialOrder.orderNo "REFUND" $remaining
Api PUT "/order/v1/admin/after-sales/$finalSale/audit?approved=true" $null $adminToken | Out-Null
Api PUT "/order/v1/admin/after-sales/$finalSale/refunded" $null $adminToken | Out-Null
$finalState = Api GET "/order/v1/detail/$($partialOrder.orderNo)" $null $customerToken
if ($finalState.status -ne 7) { throw "Expected REFUNDED(7), got $($finalState.status)" }
$walletAfterRefund = Api GET "/user/v1/points" $null $customerToken
if ([int]$walletAfterRefund.balance -ne 0) {
  throw "Expected points to return to zero after full refund, got $($walletAfterRefund.balance)"
}
$couponsAfterRefund = Api GET "/coupon/v1/mine" $null $customerToken
$restoredCoupon = $couponsAfterRefund | Where-Object id -eq $couponRecordId | Select-Object -First 1
if (-not $restoredCoupon -or $restoredCoupon.status -ne 0) {
  throw "Expected consumed coupon to be restored after full refund"
}

$stockBeforeRefund = Product-Stock $product.id $sku.id
$refundOrder = Create-Order $customerToken $addressId $product.id $sku.id
$refundPaid = Pay-Order $customerToken $refundOrder.orderNo
$refundSale = Apply-AfterSale $customerToken $refundOrder.orderNo "REFUND" $refundPaid.payAmount
Api PUT "/order/v1/admin/after-sales/$refundSale/audit?approved=true" $null $adminToken | Out-Null
Api PUT "/order/v1/admin/after-sales/$refundSale/refunded" $null $adminToken | Out-Null
$stockAfterRefund = Product-Stock $product.id $sku.id
if ($stockAfterRefund -ne $stockBeforeRefund) {
  throw "Expected unshipped full refund to restore stock: before=$stockBeforeRefund after=$stockAfterRefund"
}

$stockBeforeReturn = Product-Stock $product.id $sku.id
$returnOrder = Create-Order $customerToken $addressId $product.id $sku.id
$returnPaid = Pay-Order $customerToken $returnOrder.orderNo
Api PUT "/order/v1/admin/ship" @{
  orderNo = $returnOrder.orderNo
  shippingCompany = "SF"
  trackingNo = "SF$suffix"
} $adminToken | Out-Null
Api POST "/order/v1/admin/logistics/events" @{
  orderNo = $returnOrder.orderNo
  description = "in transit"
  location = "sorting center"
} $adminToken | Out-Null
$logistics = Api GET "/order/v1/logistics/$($returnOrder.orderNo)" $null $customerToken
if (-not ($logistics.events | Where-Object { $_.description -eq "in transit" })) {
  throw "Expected admin logistics event to be visible to customer"
}
Api PUT "/order/v1/admin/ship" @{
  orderNo = $returnOrder.orderNo
  shippingCompany = "SF"
  trackingNo = "SF$suffix"
} $adminToken | Out-Null
Api PUT "/order/v1/confirm/$($returnOrder.orderNo)" $null $customerToken | Out-Null
$returnDetail = Api GET "/order/v1/detail/$($returnOrder.orderNo)" $null $customerToken
$returnSale = Apply-AfterSale $customerToken $returnOrder.orderNo "RETURN" $returnPaid.payAmount @(
  @{ orderItemId = $returnDetail.items[0].id; quantity = 1 }
)
Api PUT "/order/v1/admin/after-sales/$returnSale/audit?approved=true" $null $adminToken | Out-Null
Api PUT "/order/v1/admin/after-sales/$returnSale/audit?approved=true" $null $adminToken | Out-Null
$returning = Wait-OrderStatus $customerToken $returnOrder.orderNo 8
Api PUT "/order/v1/after-sales/$returnSale/return-shipping?company=SF&trackingNo=RETURN$suffix" `
  $null $customerToken | Out-Null
Api PUT "/order/v1/admin/after-sales/$returnSale/return-received" $null $adminToken | Out-Null
Api PUT "/order/v1/admin/after-sales/$returnSale/return-received" $null $adminToken | Out-Null
$stockAfterReturn = Product-Stock $product.id $sku.id
if ($stockAfterReturn -ne $stockBeforeReturn) {
  throw "Expected returned goods to restore stock: before=$stockBeforeReturn after=$stockAfterReturn"
}
Api PUT "/order/v1/admin/after-sales/$returnSale/refunded" $null $adminToken | Out-Null
Api PUT "/order/v1/admin/after-sales/$returnSale/refunded" $null $adminToken | Out-Null
$returned = Wait-OrderStatus $customerToken $returnOrder.orderNo 7

$customerInfo = Api GET "/user/v1/info" $null $customerToken
Api PUT "/user/v1/admin/users/role" @{
  userId = $customerInfo.id
  role = 2
  reason = "automated operator permission verification"
} $adminToken | Out-Null
$operatorToken = Api POST "/user/v1/login" @{ mail = $mail; pwd = $password }
Api GET "/order/v1/admin/page?pageNum=1&pageSize=5" $null $operatorToken | Out-Null
$operatorProductDenied = $false
try {
  Api GET "/product/v1/page?pageNum=1&pageSize=5" $null $operatorToken | Out-Null
} catch {
  if ($_.Exception.Message -match "code=250010") {
    $operatorProductDenied = $true
  } else {
    throw
  }
}
if (-not $operatorProductDenied) {
  throw "Expected operator role to be denied product administration"
}

[pscustomobject]@{
  customer = $mail
  categoryCouponId = $couponId
  pointsAfterPayment = $walletAfterPay.balance
  pointsAfterOrderDeduction = $walletAfterDeduction.balance
  pointsAfterCancel = $walletAfterCancel.balance
  pointsAfterFullRefund = $walletAfterRefund.balance
  outsideCategoryCouponRejected = $outsideCategoryRejected
  cartClearedAfterOrder = $true
  logisticsEventVisible = $true
  partialRefundStatus = $partialState.status
  secondPartialReachedFullRefund = $finalState.status
  restoredCouponStatus = $restoredCoupon.status
  unshippedRefundStockBefore = $stockBeforeRefund
  unshippedRefundStockAfter = $stockAfterRefund
  returnFlowOrderStatus = $returning.status
  returnedRefundStockBefore = $stockBeforeReturn
  returnedRefundStockAfter = $stockAfterReturn
  finalReturnRefundStatus = $returned.status
  operatorOrderAccess = "allowed"
  operatorProductAccess = "denied"
} | Format-List
