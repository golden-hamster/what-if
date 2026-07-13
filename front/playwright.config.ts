import { defineConfig, devices } from '@playwright/test'

const frontPort = Number(process.env.PLAYWRIGHT_FRONT_PORT ?? 5173)
const frontUrl = `http://127.0.0.1:${frontPort}`

export default defineConfig({
  expect: {
    timeout: 5_000,
  },
  reporter: [['html', { open: 'never' }], ['list']],
  retries: process.env.CI ? 2 : 0,
  testDir: './e2e',
  use: {
    baseURL: frontUrl,
    trace: 'retain-on-failure',
  },
  webServer: {
    command: `npm.cmd run dev -- --host 127.0.0.1 --port ${frontPort}`,
    env: {
      VITE_API_BASE_URL: 'http://127.0.0.1:18080',
    },
    reuseExistingServer: false,
    timeout: 30_000,
    url: frontUrl,
  },
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'] },
    },
  ],
  workers: 1,
})
