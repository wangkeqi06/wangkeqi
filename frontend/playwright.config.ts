import { defineConfig, devices } from '@playwright/test'
import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

function loadLocalEnvironment() {
  const envFile = resolve(dirname(fileURLToPath(import.meta.url)), '../config/.env')
  try {
    for (const line of readFileSync(envFile, 'utf8').split(/\r?\n/)) {
      const match = line.match(/^\s*([A-Z][A-Z0-9_]*)\s*=(.*)$/)
      if (!match || process.env[match[1]] !== undefined) continue
      let value = match[2].trim()
      if ((value.startsWith('"') && value.endsWith('"'))
        || (value.startsWith("'") && value.endsWith("'"))) {
        value = value.slice(1, -1)
      }
      process.env[match[1]] = value
    }
  } catch (error) {
    if ((error as NodeJS.ErrnoException).code !== 'ENOENT') throw error
  }
}

loadLocalEnvironment()

if (!process.env.SHOP_ADMIN_PASSWORD) {
  throw new Error('SHOP_ADMIN_PASSWORD must be configured in config/.env before running E2E tests')
}

export default defineConfig({
  testDir: './e2e',
  timeout: 60_000,
  // 这些用例打的是同一套真实服务 + 同一个数据库，并行跑会互相踩：
  // 例如 admin-console 会创建再删除商品，account-security 恰好点到了那个商品就会 404。
  // 串行执行是这类"共享环境集成测试"的合理选择。
  fullyParallel: false,
  workers: 1,
  use: {
    baseURL: process.env.SHOP_FRONTEND_URL || 'http://127.0.0.1:5173',
    actionTimeout: 10_000,
    navigationTimeout: 20_000,
    trace: 'retain-on-failure'
  },
  projects: [
    { name: 'edge', use: { ...devices['Desktop Edge'], channel: 'msedge' } }
  ],
  webServer: process.env.SHOP_FRONTEND_URL ? undefined : {
    command: 'npm.cmd run dev -- --host 127.0.0.1',
    url: 'http://127.0.0.1:5173',
    reuseExistingServer: true,
    timeout: 60_000
  }
})
