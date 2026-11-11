import { expect, test } from '@playwright/test'

test('home page presents QiLin Shop without console errors', async ({ page }) => {
  const errors: string[] = []
  page.on('pageerror', (error) => errors.push(error.message))
  await page.goto('/')
  await expect(page.getByText('麒麟商城').first()).toBeVisible()
  await expect(page.getByText('好物有序')).toBeVisible()
  await page.screenshot({ path: 'test-results/home.png', fullPage: true })
  expect(errors).toEqual([])
})
