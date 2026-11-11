import { expect, test, type APIRequestContext } from '@playwright/test'

const gateway = 'http://127.0.0.1:8080'

async function call<T>(
  request: APIRequestContext,
  method: 'get' | 'post' | 'put' | 'delete',
  path: string,
  body?: unknown,
  token?: string
): Promise<T> {
  const response = await request[method](`${gateway}/api${path}`, {
    data: body,
    headers: token ? { Authorization: token } : undefined
  })
  const payload = await response.json()
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${payload.msg}`).toBeTruthy()
  expect(payload.code, `${method.toUpperCase()} ${path}: ${payload.msg}`).toBe(200)
  return payload.data as T
}

async function createAccount(request: APIRequestContext, suffix: number) {
  const captchaResponse = await request.get(`${gateway}/api/user/v1/captcha`)
  expect(captchaResponse.status()).toBe(200)
  const captchaCode = captchaResponse.headers()['x-captcha-code']
  expect(captchaCode).toMatch(/^\d{4}$/)

  const mail = `lifecycle${suffix}@qq.com`
  const password = 'Lifecycle123!'
  const emailCode = await call<any>(request, 'post', '/user/v1/email-code', {
    mail,
    scene: 'REGISTER',
    captchaCode
  })
  expect(emailCode.mockCode).toMatch(/^\d{6}$/)
  const reusedCaptcha = await request.post(`${gateway}/api/user/v1/email-code`, {
    data: { mail, scene: 'REGISTER', captchaCode }
  })
  expect((await reusedCaptcha.json()).code).toBe(400)
  await call(request, 'post', '/user/v1/register', {
    name: '接口生命周期用户',
    mail,
    pwd: password,
    verificationCode: emailCode.mockCode
  })
  const token = await call<string>(request, 'post', '/user/v1/login', { mail, pwd: password })
  return { mail, password, token }
}

test('catalog, cart, order cancellation, coupon and AI lifecycle APIs', async ({ playwright }) => {
  test.setTimeout(180_000)
  const customer = await playwright.request.newContext()
  const admin = await playwright.request.newContext()
  const anonymous = await playwright.request.newContext()
  const suffix = Date.now()

  const unauthorized = await anonymous.get(`${gateway}/api/product/v1/cart/list`)
  expect(unauthorized.status()).toBe(401)
  const internal = await anonymous.get(`${gateway}/api/order/v1/internal/review/eligibility?orderNo=x&productId=1`)
  expect(internal.status()).toBe(403)

  const account = await createAccount(customer, suffix)
  const categories = await call<any[]>(customer, 'get', '/product/v1/category/tree')
  const brands = await call<any[]>(customer, 'get', '/product/v1/brands')
  expect(categories.length).toBeGreaterThan(0)
  expect(brands.length).toBeGreaterThan(0)
  const productPage = await call<any>(
    customer, 'get', '/product/v1/list?pageNum=1&pageSize=20&inStock=true&sort=price_asc'
  )
  const product = productPage.records.find((item: any) => item.stock > 0)
  expect(product).toBeTruthy()
  const detail = await call<any>(customer, 'get', `/product/v1/detail/${product.id}`)
  const sku = detail.skus.find((item: any) => item.stock > 0)
  expect(sku).toBeTruthy()
  await call(customer, 'get', `/product/v1/reviews/product/${product.id}`)

  const addressId = await call<number>(customer, 'post', '/user/v1/address/add', {
    receiveName: '生命周期用户',
    phone: '13700137000',
    province: '江苏省',
    city: '南京市',
    region: '鼓楼区',
    detailAddress: '中山路 66 号生命周期测试地址',
    defaultStatus: 1
  })
  expect(addressId).toBeGreaterThan(0)
  await call(customer, 'put', '/user/v1/address/update', {
    id: addressId,
    receiveName: '生命周期用户',
    phone: '13700137000',
    province: '江苏省',
    city: '南京市',
    region: '鼓楼区',
    detailAddress: '中山路 88 号地址修改验证',
    defaultStatus: 1
  })
  const address = await call<any>(customer, 'get', `/user/v1/address/detail/${addressId}`)
  expect(address.detailAddress).toContain('88 号')
  const addresses = await call<any[]>(customer, 'get', '/user/v1/address/list')
  expect(addresses.some((item) => item.id === addressId)).toBeTruthy()

  await call(customer, 'post', `/product/v1/cart/add?productId=${product.id}&skuId=${sku.id}&num=1`)
  let cart = await call<any>(customer, 'get', '/product/v1/cart/list')
  expect(cart.items.length).toBe(1)
  const itemKey = cart.items[0].itemKey
  await call(customer, 'put', `/product/v1/cart/num?itemKey=${encodeURIComponent(itemKey)}&num=2`)
  await call(customer, 'put', `/product/v1/cart/checked?itemKey=${encodeURIComponent(itemKey)}&checked=false`)
  cart = await call<any>(customer, 'get', '/product/v1/cart/list')
  expect(cart.items[0].num).toBe(2)
  expect(cart.items[0].checked).toBe(false)
  await call(customer, 'put', '/product/v1/cart/checked/all?checked=true')
  expect(await call<number>(customer, 'get', '/product/v1/cart/count')).toBeGreaterThan(0)
  await call(customer, 'delete', `/product/v1/cart/remove?itemKey=${encodeURIComponent(itemKey)}`)
  expect((await call<any>(customer, 'get', '/product/v1/cart/list')).items).toHaveLength(0)

  await call(customer, 'post', `/product/v1/favorites/${product.id}`)
  expect((await call<any[]>(customer, 'get', '/product/v1/favorites')).map((item) => item.id))
    .toContain(product.id)
  await call(customer, 'delete', `/product/v1/favorites/${product.id}`)
  expect((await call<any[]>(customer, 'get', '/product/v1/favorites')).map((item) => item.id))
    .not.toContain(product.id)
  await call(customer, 'post', `/product/v1/history/${product.id}`)
  expect((await call<any[]>(customer, 'get', '/product/v1/history')).map((item) => item.id))
    .toContain(product.id)
  await call(customer, 'delete', '/product/v1/history')
  expect(await call<any[]>(customer, 'get', '/product/v1/history')).toHaveLength(0)

  const stockBefore = Number(sku.stock)
  const order = await call<any>(customer, 'post', '/order/v1/create', {
    tradeNo: crypto.randomUUID(),
    addressId,
    remark: '取消订单库存回滚验证',
    items: [{ productId: product.id, skuId: sku.id, num: 1 }]
  })
  expect(order.orderNo).toBeTruthy()
  const stockAfterCreate = Number((await call<any>(
    customer, 'get', `/product/v1/detail/${product.id}`
  )).skus.find((item: any) => item.id === sku.id).stock)
  expect(stockAfterCreate).toBe(stockBefore - 1)
  await call(customer, 'put', `/order/v1/cancel/${order.orderNo}`)
  const canceled = await call<any>(customer, 'get', `/order/v1/detail/${order.orderNo}`)
  expect(canceled.status).toBe(2)
  const stockAfterCancel = Number((await call<any>(
    customer, 'get', `/product/v1/detail/${product.id}`
  )).skus.find((item: any) => item.id === sku.id).stock)
  expect(stockAfterCancel).toBe(stockBefore)

  const adminToken = await call<string>(admin, 'post', '/user/v1/login', {
    mail: process.env.SHOP_ADMIN_EMAIL,
    pwd: process.env.SHOP_ADMIN_PASSWORD
  })
  expect((await call<any[]>(admin, 'get', '/user/v1/admin/users', undefined, adminToken)).length)
    .toBeGreaterThan(0)
  expect((await call<any>(
    admin, 'get', '/product/v1/page?pageNum=1&pageSize=5', undefined, adminToken
  )).records.length).toBeGreaterThan(0)
  await call(admin, 'get', '/product/v1/admin/low-stock?threshold=10', undefined, adminToken)
  await call(admin, 'get', '/order/v1/admin/stats', undefined, adminToken)
  await call(admin, 'get', '/order/v1/admin/page?pageNum=1&pageSize=5', undefined, adminToken)
  await call(admin, 'get', '/coupon/v1/admin/templates', undefined, adminToken)
  await call(admin, 'get', '/seckill/v1/activities')
  await call(admin, 'get', '/ai/v1/admin/stats', undefined, adminToken)
  const couponId = await call<number>(admin, 'post', '/coupon/v1/admin/create', {
    name: `接口限领验证券-${suffix}`,
    type: 'FULL_REDUCTION',
    thresholdAmount: 1,
    discountAmount: 1,
    discountRate: null,
    scopeType: 'ALL',
    categoryId: null,
    productIds: [],
    startTime: new Date(Date.now() - 60_000).toISOString().slice(0, 19),
    endTime: new Date(Date.now() + 86_400_000).toISOString().slice(0, 19),
    totalQuantity: 3,
    perUserLimit: 1
  }, adminToken)
  await call(admin, 'put', `/coupon/v1/admin/${couponId}/publish?enabled=true`, undefined, adminToken)
  await call(customer, 'post', `/coupon/v1/claim/${couponId}`, undefined, account.token)
  const duplicateClaim = await customer.post(
    `${gateway}/api/coupon/v1/claim/${couponId}`,
    { headers: { Authorization: account.token } }
  )
  const duplicateBody = await duplicateClaim.json()
  expect(duplicateBody.code).toBe(409)

  const invalidConversation = await customer.get(
    `${gateway}/api/ai/v1/conversations/999999999/messages`,
    { headers: { Authorization: account.token } }
  )
  expect((await invalidConversation.json()).code).toBe(404)
  const invalidSeckill = await customer.post(
    `${gateway}/api/seckill/v1/activities/999999999/reserve`,
    {
      headers: { Authorization: account.token },
      data: { requestId: crypto.randomUUID(), addressId }
    }
  )
  expect((await invalidSeckill.json()).code).toBe(404)

  const conversationId = await call<number>(customer, 'post', '/ai/v1/conversations', {
    title: '生命周期会话'
  }, account.token)
  expect((await call<any[]>(customer, 'get', '/ai/v1/conversations', undefined, account.token))
    .some((item) => item.id === conversationId)).toBeTruthy()
  expect(await call<any[]>(
    customer, 'get', `/ai/v1/conversations/${conversationId}/messages`, undefined, account.token
  )).toHaveLength(0)
  await call(customer, 'delete', `/ai/v1/conversations/${conversationId}`, undefined, account.token)

  await call(customer, 'delete', `/user/v1/address/delete?idList=${addressId}`, undefined, account.token)
  expect((await call<any[]>(customer, 'get', '/user/v1/address/list', undefined, account.token)))
    .toHaveLength(0)

  await customer.dispose()
  await admin.dispose()
  await anonymous.dispose()
})
