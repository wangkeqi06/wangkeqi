import { expect, test, type Page } from '@playwright/test'

async function waitForCaptcha(page: Page): Promise<string> {
  const response = await page.waitForResponse((candidate) =>
    candidate.url().includes('/api/user/v1/captcha') && candidate.status() === 200
  )
  const code = response.headers()['x-captcha-code']
  expect(code, 'Mock 邮件模式应返回可自动化的图形验证码').toMatch(/^\d{4}$/)
  return code
}

async function readMockCode(page: Page): Promise<string> {
  const text = await page.locator('.mock-code').last().innerText()
  const code = text.match(/\d{6}/)?.[0]
  expect(code, '应显示开发环境 Mock 邮箱验证码').toBeTruthy()
  return code!
}

async function login(page: Page, mail: string, password: string) {
  await page.goto('/login')
  await page.getByLabel('QQ 邮箱').fill(mail)
  await page.getByLabel('密码').fill(password)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page).toHaveURL(/\/$/)
}

test('captcha refresh, account recovery, profile, password and email security', async ({ browser }) => {
  test.setTimeout(180_000)

  const context = await browser.newContext()
  const page = await context.newPage()
  const consoleErrors: string[] = []
  page.on('console', (message) => {
    if (message.type() === 'error') consoleErrors.push(message.text())
  })
  const suffix = Date.now()
  const mail = `account${suffix}@qq.com`
  const reboundMail = `rebound${suffix}@qq.com`
  const initialPassword = 'Account123!'
  const resetPassword = 'Account456!'
  const changedPassword = 'Account789!'

  const initialCaptcha = waitForCaptcha(page)
  await page.goto('/register')
  const firstCaptcha = await initialCaptcha
  const captchaImage = page.getByAltText('图形验证码')
  await expect(captchaImage).toBeVisible()
  await expect.poll(() => captchaImage.evaluate((image) => (image as HTMLImageElement).naturalWidth))
    .toBe(128)

  await page.getByLabel('昵称').fill('账户安全测试')
  await page.getByLabel('QQ 邮箱').fill(mail)
  const wrongCaptcha = firstCaptcha === '9999' ? '0000' : '9999'
  await page.getByLabel('图形验证码', { exact: true }).fill(wrongCaptcha)
  await page.getByRole('button', { name: '获取验证码' }).click()
  await expect(page.getByText('图形验证码错误，请重新输入')).toBeVisible()

  const refreshedCaptcha = waitForCaptcha(page)
  await page.getByRole('button', { name: '刷新图形验证码' }).click()
  const validCaptcha = await refreshedCaptcha
  await page.getByLabel('图形验证码', { exact: true }).fill(validCaptcha)
  await page.getByRole('button', { name: '获取验证码' }).click()
  const registrationCode = await readMockCode(page)
  await page.getByLabel('邮箱验证码').fill(registrationCode)
  await page.getByLabel('密码', { exact: true }).fill(initialPassword)
  await page.getByLabel('确认密码').fill(initialPassword)
  await page.getByRole('button', { name: '注册', exact: true }).click()
  await expect(page).toHaveURL(/\/login/)

  await page.getByLabel('QQ 邮箱').fill(mail)
  await page.getByLabel('密码').fill(initialPassword)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page).toHaveURL(/\/$/)

  await page.goto('/profile')
  await page.getByLabel('昵称').fill('账户安全已验')
  await page.getByLabel('个性签名').fill('验证资料、地址和账户安全完整分支。')
  await page.getByRole('button', { name: '保存资料' }).click()
  await expect(page.getByText('个人资料已更新')).toBeVisible()

  await page.getByRole('button', { name: '收货地址' }).click()
  await page.getByLabel('收货人').fill('账户测试用户')
  await page.getByLabel('手机号').fill('13900139000')
  await page.getByLabel('省份').fill('浙江省')
  await page.getByLabel('城市').fill('杭州市')
  await page.getByLabel('区县').fill('西湖区')
  await page.getByLabel('详细地址').fill('文三路 88 号账户安全测试地址')
  await page.getByRole('button', { name: '保存地址' }).click()
  await expect(page.getByText('收货地址已新增')).toBeVisible()
  const addressCard = page.locator('.notification-card', { hasText: '账户测试用户' })
  await expect(addressCard).toBeVisible()
  await addressCard.getByRole('button', { name: '编辑' }).click()
  await page.getByLabel('详细地址').fill('文三路 99 号地址修改验证')
  await page.getByRole('button', { name: '保存修改' }).click()
  await expect(page.getByText('收货地址已更新')).toBeVisible()
  await expect(page.getByText(/文三路 99 号/)).toBeVisible()
  page.once('dialog', (dialog) => dialog.accept())
  await addressCard.getByRole('button', { name: '删除' }).click()
  await expect(addressCard).toHaveCount(0)

  await page.getByRole('button', { name: '退出' }).click()
  await expect(page).toHaveURL(/\/$/)
  const resetCaptchaPromise = waitForCaptcha(page)
  await page.goto('/forgot')
  const resetCaptcha = await resetCaptchaPromise
  await page.getByLabel('QQ 邮箱').fill(mail)
  await page.getByLabel('图形验证码', { exact: true }).fill(resetCaptcha)
  await page.getByRole('button', { name: '获取验证码' }).click()
  const resetCode = await readMockCode(page)
  await page.getByLabel('邮箱验证码').fill(resetCode)
  await page.getByLabel('新密码').fill(resetPassword)
  await page.getByRole('button', { name: '重置密码' }).click()
  await expect(page).toHaveURL(/\/login/)
  await login(page, mail, resetPassword)

  await page.goto('/profile')
  await page.getByRole('button', { name: '账户安全' }).click()
  const passwordForm = page.locator('form', { hasText: '修改密码' })
  const passwordInputs = passwordForm.locator('input')
  await passwordInputs.nth(0).fill(resetPassword)
  await passwordInputs.nth(1).fill(changedPassword)
  await passwordInputs.nth(2).fill(changedPassword)
  await passwordForm.getByRole('button', { name: '修改密码' }).click()
  await expect(page.getByText('密码已修改，请重新登录')).toBeVisible()
  await login(page, mail, changedPassword)

  await page.goto('/profile')
  const bindCaptchaPromise = waitForCaptcha(page)
  await page.getByRole('button', { name: '账户安全' }).click()
  const bindCaptcha = await bindCaptchaPromise
  const bindForm = page.locator('form', { hasText: '更换邮箱' })
  await bindForm.getByLabel('新 QQ 邮箱').fill(reboundMail)
  await bindForm.getByRole('textbox', { name: '更换邮箱图形验证码', exact: true }).fill(bindCaptcha)
  await bindForm.getByRole('button', { name: '获取' }).click()
  const bindCode = await readMockCode(page)
  await bindForm.getByLabel('更换邮箱验证码').fill(bindCode)
  await bindForm.getByLabel('当前密码').fill(changedPassword)
  await bindForm.getByRole('button', { name: '确认更换' }).click()
  await expect(page.getByText('邮箱已更新，请重新登录')).toBeVisible()
  await login(page, reboundMail, changedPassword)

  await page.goto('/products')
  const productCard = page.locator('.product-card').first()
  await expect(productCard).toBeVisible()
  await productCard.click()
  await expect(page.locator('.product-detail')).toBeVisible()
  await page.goto('/history')
  await expect(page.locator('.product-card').first()).toBeVisible()
  await page.getByRole('button', { name: '清空历史' }).click()
  await expect(page.getByText('暂无浏览记录')).toBeVisible()
  expect(consoleErrors).toEqual([])

  await context.close()
})
