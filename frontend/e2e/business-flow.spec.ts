import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

const gateway = 'http://127.0.0.1:8080'
const adminMail = process.env.SHOP_ADMIN_EMAIL || 'admin@shop.com'
const adminPassword = process.env.SHOP_ADMIN_PASSWORD!

async function apiData<T>(
  request: APIRequestContext,
  method: 'get' | 'post' | 'put',
  path: string,
  body?: unknown,
  token?: string
): Promise<T> {
  const response = await request[method](`${gateway}/api${path}`, {
    data: body,
    headers: token ? { Authorization: token } : undefined
  })
  const payload = await response.json()
  if (!response.ok() || payload.code !== 200) {
    throw new Error(`${method.toUpperCase()} ${path}: ${payload.msg || response.status()}`)
  }
  return payload.data as T
}

async function loginApi(request: APIRequestContext, mail: string, pwd: string) {
  return apiData<string>(request, 'post', '/user/v1/login', { mail, pwd })
}

async function waitForOrderStatus(
  request: APIRequestContext,
  token: string,
  orderNo: string,
  expected: number
) {
  await expect.poll(async () => {
    const order = await apiData<any>(request, 'get', `/order/v1/detail/${orderNo}`, undefined, token)
    return order.status
  }, { timeout: 30_000 }).toBe(expected)
}

async function fillProfileAddress(page: Page) {
  await page.goto('/profile')
  await page.getByRole('button', { name: '收货地址' }).click()
  await page.getByLabel('收货人').fill('麒麟测试用户')
  await page.getByLabel('手机号').fill('13800138000')
  await page.getByLabel('省份').fill('上海市')
  await page.getByLabel('城市').fill('上海市')
  await page.getByLabel('区县').fill('浦东新区')
  await page.getByLabel('默认地址').selectOption('1')
  await page.getByLabel('详细地址').fill('世纪大道 100 号麒麟商城测试地址')
  await page.getByRole('button', { name: '保存地址' }).click()
  await expect(page.getByText('收货地址已新增')).toBeVisible()
}

test('complete commerce, payment, fulfillment, review, refund and AI flow', async ({
  browser,
  request,
  playwright
}) => {
  test.setTimeout(240_000)

  const adminRequest = await playwright.request.newContext()
  const adminToken = await loginApi(adminRequest, adminMail, adminPassword)
  const suffix = Date.now()
  const couponName = `全量验收券-${suffix}`
  const couponId = await apiData<number>(adminRequest, 'post', '/coupon/v1/admin/create', {
    name: couponName,
    type: 'FULL_REDUCTION',
    thresholdAmount: 1,
    discountAmount: 1,
    discountRate: null,
    scopeType: 'ALL',
    categoryId: null,
    productIds: [],
    startTime: new Date(Date.now() - 60_000).toISOString().slice(0, 19),
    endTime: new Date(Date.now() + 86_400_000).toISOString().slice(0, 19),
    totalQuantity: 50,
    perUserLimit: 2
  }, adminToken)
  await apiData(adminRequest, 'put', `/coupon/v1/admin/${couponId}/publish?enabled=true`, undefined, adminToken)

  const productPageData = await apiData<any>(
    request, 'get', '/product/v1/list?pageNum=1&pageSize=20&inStock=true&sort=sales_desc'
  )
  const product = productPageData.records.find((item: any) => item.stock > 0)
  expect(product).toBeTruthy()
  const detail = await apiData<any>(request, 'get', `/product/v1/detail/${product.id}`)
  const sku = detail.skus.find((item: any) => item.stock > 0)
  expect(sku).toBeTruthy()

  const admin = await browser.newContext()
  const adminPage = await admin.newPage()
  await adminPage.goto('/login')
  await adminPage.getByLabel('QQ 邮箱').fill(adminMail)
  await adminPage.getByLabel('密码').fill(adminPassword)
  await adminPage.getByRole('button', { name: '登录' }).click()
  await expect(adminPage).toHaveURL(/\/$/)

  const customer = await browser.newContext()
  const page = await customer.newPage()
  const mail = `qilin${suffix}@qq.com`
  const customerPassword = 'QilinTest123!'

  const captchaResponsePromise = page.waitForResponse((response) =>
    response.url().includes('/api/user/v1/captcha') && response.status() === 200
  )
  await page.goto('/register')
  const captchaResponse = await captchaResponsePromise
  const captchaCode = captchaResponse.headers()['x-captcha-code']
  expect(captchaCode, 'Mock 邮件模式下应返回可自动化的图形验证码').toMatch(/^\d{4}$/)
  const captchaImage = page.getByAltText('图形验证码')
  await expect(captchaImage).toBeVisible()
  await expect.poll(() => captchaImage.evaluate((image) => (image as HTMLImageElement).naturalWidth))
    .toBeGreaterThan(0)
  await page.getByLabel('昵称').fill('麒麟全流程用户')
  await page.getByLabel('QQ 邮箱').fill(mail)
  await page.getByLabel('图形验证码', { exact: true }).fill(captchaCode)
  const refreshedCaptchaPromise = page.waitForResponse((response) =>
    response.url().includes('/api/user/v1/captcha') && response.status() === 200
  )
  await page.getByRole('button', { name: '获取验证码' }).click()
  await refreshedCaptchaPromise
  await expect(page.locator('.mock-code strong')).toBeVisible()
  const verificationCode = (await page.locator('.mock-code strong').innerText()).trim()
  await page.getByLabel('邮箱验证码').fill(verificationCode)
  await page.getByLabel('密码', { exact: true }).fill(customerPassword)
  await page.getByLabel('确认密码').fill(customerPassword)
  await page.getByRole('button', { name: '注册' }).click()
  await expect(page).toHaveURL(/\/login/)
  await page.getByLabel('QQ 邮箱').fill(mail)
  await page.getByLabel('密码').fill(customerPassword)
  await page.getByRole('button', { name: '登录' }).click()
  await expect(page).toHaveURL(/\/$/)

  const customerToken = await loginApi(request, mail, customerPassword)
  expect(customerToken).not.toBe('')

  await page.goto('/profile')
  await page.locator('input[type="file"]').first().setInputFiles(
    'public/assets/products/real/iphone16pro.jpg'
  )
  await expect(page.getByText('头像已更新')).toBeVisible()

  await fillProfileAddress(page)
  const addresses = await apiData<any[]>(request, 'get', '/user/v1/address/list', undefined, customerToken)
  expect(addresses.length).toBeGreaterThan(0)

  await page.goto('/coupons')
  const couponCard = page.locator('.coupon-card', { hasText: couponName })
  await expect(couponCard).toBeVisible()
  await couponCard.getByRole('button', { name: /立即领取/ }).click()
  await expect(page.getByText(couponName).last()).toBeVisible()

  await page.goto('/products')
  await page.getByPlaceholder(/搜索品牌或商品/).fill(product.name)
  await page.getByRole('button', { name: '筛选' }).click()
  const productCard = page.locator('.product-card', { hasText: product.name }).first()
  await expect(productCard).toBeVisible()
  await productCard.click()
  await page.getByRole('button', { name: '收藏' }).click()
  await expect(page.getByText('已收藏')).toBeVisible()
  await page.getByRole('button', { name: '加入购物车' }).click()
  await expect(page.getByText('已加入购物车')).toBeVisible()

  await page.goto('/cart')
  await page.getByRole('link', { name: '去结算' }).click()
  await expect(page.getByText('确认订单')).toBeVisible()
  await page.getByLabel('优惠券').selectOption({ label: couponName })
  await page.getByRole('button', { name: '提交订单' }).click()
  await expect(page).toHaveURL(/\/payment\//)
  const orderNo = page.url().split('/').pop()!
  await page.getByRole('radio', { name: /Mock/ }).check()
  await page.getByRole('button', { name: '使用 Mock 支付' }).click()
  await page.getByRole('button', { name: '确认 Mock 支付' }).click()
  await expect(page).toHaveURL(/\/payment-result/)
  await waitForOrderStatus(request, customerToken, orderNo, 1)

  adminPage.on('dialog', async (dialog) => {
    if (dialog.type() === 'prompt') {
      await dialog.accept(dialog.message().includes('物流公司') ? '顺丰速运' : `SF${suffix}`)
    } else {
      await dialog.accept()
    }
  })
  await adminPage.goto('/admin')
  await adminPage.getByRole('button', { name: '订单', exact: true }).click()
  const adminOrderRow = adminPage.locator('tr', { hasText: orderNo })
  await expect(adminOrderRow).toBeVisible()
  await adminOrderRow.getByRole('button', { name: '发货' }).click()
  await waitForOrderStatus(request, customerToken, orderNo, 4)

  await page.goto('/orders')
  await page.locator('.order-card', { hasText: orderNo }).getByRole('button', { name: '确认收货' }).click()
  await waitForOrderStatus(request, customerToken, orderNo, 3)

  await page.goto(`/orders/${orderNo}`)
  await page.getByRole('button', { name: '评价商品' }).first().click()
  await page.getByLabel('评分').selectOption('5')
  await page.getByLabel('评价内容').fill('真实全流程验收评价：商品与物流信息正常。')
  await page.getByRole('button', { name: '提交评价' }).click()
  await expect(page.getByText('评价已提交')).toBeVisible()

  await page.goto('/after-sales')
  await page.getByLabel('订单').selectOption(orderNo)
  await page.getByLabel('退款金额').fill('1.00')
  await page.getByLabel('原因').fill('端到端验收退款')
  await page.getByLabel('说明').fill('验证售后审核、支付退款和通知链路。')
  await page.getByRole('button', { name: '提交申请' }).click()
  await expect(page.getByText(/售后单 AS\d+ 已提交/)).toBeVisible()

  await adminPage.getByRole('button', { name: '售后', exact: true }).click()
  const afterSaleRow = adminPage.locator('tr', { hasText: orderNo })
  await expect(afterSaleRow).toBeVisible()
  await afterSaleRow.getByRole('button', { name: '通过' }).click()
  await expect.poll(async () => afterSaleRow.getByRole('button', { name: '执行退款' }).count()).toBe(1)
  await afterSaleRow.getByRole('button', { name: '执行退款' }).click()
  await waitForOrderStatus(request, customerToken, orderNo, 9)

  await page.goto('/notifications')
  await expect(page.getByText('退款已完成')).toBeVisible()

  await page.goto('/')
  await page.getByRole('button', { name: /AI 选购/ }).click()
  await page.locator('.ai-input textarea').fill('用一句话说明你能查询哪些商城信息。')
  await page.getByRole('button', { name: '发送' }).click()
  await expect(page.getByRole('button', { name: '发送' })).toBeVisible({ timeout: 90_000 })
  await expect(page.locator('.ai-message.assistant').last()).not.toHaveText('正在思考…')

  const activityId = await apiData<number>(adminRequest, 'post', '/seckill/v1/admin/activities', {
    title: `全量验收秒杀-${suffix}`,
    productId: product.id,
    skuId: sku.id,
    seckillPrice: Math.max(0.01, Number(sku.price) - 1),
    totalStock: 2,
    perUserLimit: 1,
    startTime: new Date(Date.now() - 60_000).toISOString().slice(0, 19),
    endTime: new Date(Date.now() + 86_400_000).toISOString().slice(0, 19)
  }, adminToken)
  await apiData(adminRequest, 'put', `/seckill/v1/admin/activities/${activityId}/preheat`, undefined, adminToken)
  const requestId = crypto.randomUUID()
  await apiData(request, 'post', `/seckill/v1/activities/${activityId}/reserve`, {
    requestId,
    addressId: addresses[0].id
  }, customerToken)
  await expect.poll(async () => {
    const status = await apiData<any>(
      request, 'get', `/seckill/v1/requests/${requestId}`, undefined, customerToken
    )
    return status.status
  }, { timeout: 30_000 }).toBe(1)

  await admin.close()
  await customer.close()
  await adminRequest.dispose()
})
