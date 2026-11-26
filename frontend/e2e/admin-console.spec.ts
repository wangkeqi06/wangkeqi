import { expect, test } from '@playwright/test'

const adminMail = process.env.SHOP_ADMIN_EMAIL || 'admin@shop.com'
const adminPassword = process.env.SHOP_ADMIN_PASSWORD!
const gateway = 'http://127.0.0.1:8080'

test('admin console supports category, product/SKU and logistics operations', async ({ page, request }) => {
  const suffix = Date.now()
  const categoryName = `E2ECategory${suffix}`
  const updatedCategory = `${categoryName}-updated`
  const productName = `E2EProduct${suffix}`
  let adminToken = ''

  const api = async (method: 'get' | 'post' | 'put' | 'delete', path: string, data?: any) => {
    const response = await request[method](`${gateway}/api${path}`, {
      data,
      headers: adminToken ? { Authorization: adminToken } : undefined
    })
    const payload = await response.json()
    if (!response.ok() || payload.code !== 200) {
      throw new Error(`${method.toUpperCase()} ${path}: ${payload.msg}`)
    }
    return payload.data
  }

  await page.goto('/login')
  await page.getByLabel('QQ 邮箱').fill(adminMail)
  await page.getByLabel('密码').fill(adminPassword)
  await page.getByRole('button', { name: '登录' }).click()
  await expect(page).toHaveURL(/\/$/)
  adminToken = await api('post', '/user/v1/login', { mail: adminMail, pwd: adminPassword })

  try {
    await page.goto('/admin')
    await page.getByRole('button', { name: '分类', exact: true }).click()
    await expect(page.getByText('新增分类')).toBeVisible()
    await page.getByLabel('分类名称').fill(categoryName)
    await page.getByRole('button', { name: '创建分类', exact: true }).click()
    await expect(page.getByText('分类已创建')).toBeVisible()
    const categoryRow = page.locator('tr', { hasText: categoryName })
    await expect(categoryRow).toBeVisible()
    await categoryRow.getByRole('button', { name: '编辑', exact: true }).click()
    await page.getByLabel('分类名称').fill(updatedCategory)
    await page.getByRole('button', { name: '保存分类', exact: true }).click()
    await expect(page.getByText('分类已更新')).toBeVisible()
    await expect(page.locator('tr', { hasText: updatedCategory })).toBeVisible()

    await page.getByRole('button', { name: '商品', exact: true }).click()
    await expect(page.getByText('新增商品与 SKU')).toBeVisible()
    const productPanel = page.locator('section.panel', { hasText: '新增商品与 SKU' }).first()
    await page.getByLabel('商品名称').fill(productName)
    await productPanel.locator('select').first().selectOption({ label: updatedCategory })
    await page.getByLabel('展示价').fill('10')
    await page.getByLabel('划线价').fill('15')
    const skuRow = productPanel.locator('tbody tr').first().locator('input')
    await skuRow.nth(0).fill(`E2E-SKU-${suffix}`)
    await skuRow.nth(1).fill('10')
    await skuRow.nth(2).fill('5')
    await page.getByRole('button', { name: '创建商品', exact: true }).click()
    await expect(page.getByText('商品已创建')).toBeVisible()
    const productRow = page.locator('tr', { hasText: productName })
    await expect(productRow).toBeVisible()
    await productRow.getByRole('button', { name: '编辑', exact: true }).click()
    await expect(page.getByText('编辑商品与 SKU')).toBeVisible()
    const editSkuRow = page.locator('section.panel', { hasText: '编辑商品与 SKU' }).first()
      .locator('tbody tr').first().locator('input')
    await editSkuRow.nth(2).fill('8')
    await page.getByRole('button', { name: '保存商品', exact: true }).click()
    await expect(page.getByText('商品和 SKU 已更新')).toBeVisible()

    await page.getByRole('button', { name: '订单', exact: true }).click()
    await expect(page.getByText('订单查询、发货与物流轨迹')).toBeVisible()
    await expect(page.getByRole('button', { name: '录入物流' }).first()).toBeVisible()
  } finally {
    const products = await api('get', `/product/v1/page?pageNum=1&pageSize=100&keyword=${encodeURIComponent(productName)}`)
    for (const product of products.records || []) {
      if (String(product.name).includes(productName)) {
        await api('delete', `/product/v1/delete/${product.id}`)
      }
    }
    const tree = await api('get', '/product/v1/category/tree')
    const flatten = (rows: any[]): any[] => (rows || []).flatMap((row) => [row, ...flatten(row.children || [])])
    for (const category of flatten(tree)) {
      if (category.name === updatedCategory || category.name === categoryName) {
        await api('delete', `/product/v1/category/delete/${category.id}`)
      }
    }
  }
})
