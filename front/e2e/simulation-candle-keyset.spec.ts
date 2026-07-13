import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'
import { mkdir } from 'node:fs/promises'
import type { IncomingMessage, ServerResponse } from 'node:http'
import { createServer } from 'node:http'
import { dirname } from 'node:path'

const mockApiPort = 18080
const frontPort = Number(process.env.PLAYWRIGHT_FRONT_PORT ?? 5173)
const frontOrigin = `http://127.0.0.1:${frontPort}`
const authSessionScript = `
  localStorage.setItem('whatif.auth.v1', JSON.stringify({
    accessToken: 'mock-token',
    user: {
      userId: 1,
      username: 'demo',
      nickname: 'Demo Trader',
      role: 'USER'
    }
  }));
`

let olderPageRequestCount = 0
let mockApiServer: ReturnType<typeof createServer>

test.beforeAll(async () => {
  mockApiServer = createServer(handleRequest)
  await new Promise<void>((resolve) => {
    mockApiServer.listen(mockApiPort, '127.0.0.1', resolve)
  })
})

test.afterAll(async () => {
  await new Promise<void>((resolve) => {
    mockApiServer.close(() => resolve())
  })
})

test.beforeEach(() => {
  olderPageRequestCount = 0
})

test('차트 왼쪽 이동 시 과거 캔들 페이지를 한 번만 병합한다', async ({ page }) => {
  await page.addInitScript(authSessionScript)
  await page.goto('/simulation/1')

  const chart = page.locator('.trading-view-chart')
  await expect(chart).toBeVisible()
  await expect(chart).toHaveAttribute('data-candle-count', '500')

  await dragChartToOldestLoadedCandle(page, chart)

  await expect.poll(() => olderPageRequestCount).toBe(1)
  await expect(chart).toHaveAttribute('data-candle-count', '1000')
  await page.waitForTimeout(300)
  expect(olderPageRequestCount).toBe(1)

  const screenshotPath = process.env.PLAYWRIGHT_SCREENSHOT_PATH
  if (screenshotPath !== undefined) {
    await mkdir(dirname(screenshotPath), { recursive: true })
    await page.screenshot({ fullPage: true, path: screenshotPath })
  }
})

function handleRequest(request: IncomingMessage, response: ServerResponse) {
  const requestUrl = new URL(request.url ?? '/', `http://127.0.0.1:${mockApiPort}`)

  if (request.method === 'OPTIONS') {
    writeCorsResponse(response, 204)
    response.end()
    return
  }

  if (request.method === 'GET' && requestUrl.pathname === '/api/simulations/1') {
    writeJson(response, 200, {
      code: 200,
      data: {
        orders: [],
        positions: [],
        simulation: {
          assetSymbol: 'BTC',
          initialAsset: '100000.00000000',
          simulationId: 1,
          startTime: '2021-01-01T00:00:00',
          status: 'ACTIVE',
        },
        stats: null,
      },
      message: 'OK',
    })
    return
  }

  if (request.method === 'GET' && requestUrl.pathname === '/api/simulations/1/trading') {
    writeJson(response, 200, {
      code: 200,
      data: {
        account: {
          availableBalance: '100000.00000000',
          lockedBalance: '0.00000000',
        },
        orders: [],
        position: null,
        positionHistory: [],
      },
      message: 'OK',
    })
    return
  }

  if (request.method === 'GET' && requestUrl.pathname === '/api/simulations/1/candles') {
    const isOlderPage = requestUrl.searchParams.has('before')
    if (isOlderPage) {
      olderPageRequestCount += 1
    }

    writeJson(response, 200, {
      code: 200,
      data: {
        candlesByTimeframe: createCandlesByTimeframe(isOlderPage ? 1 : 501),
        hasMore: !isOlderPage,
        nextCursor: isOlderPage ? null : '2021-01-01T08:20:00',
      },
      message: 'OK',
    })
    return
  }

  writeJson(response, 404, { code: 404, data: null, message: 'NOT_FOUND' })
}

function createCandlesByTimeframe(startSequence: number) {
  return {
    '1d': [],
    '1h': [],
    '1m': Array.from({ length: 500 }, (_, index) => createCandle(startSequence + index, index + 1)),
    '5m': [],
    '6h': [],
    '15m': [],
    '30m': [],
  }
}

function createCandle(startSequence: number, sequence: number) {
  const openPrice = 42_000 + startSequence
  const closePrice = openPrice + 20

  return {
    closePrice: closePrice.toFixed(8),
    endSequence: startSequence,
    highPrice: (closePrice + 10).toFixed(8),
    lowPrice: (openPrice - 10).toFixed(8),
    openPrice: openPrice.toFixed(8),
    sequence,
    startSequence,
    volume: '10.00000000',
  }
}

async function dragChartToOldestLoadedCandle(page: Page, chart: ReturnType<Page['locator']>) {
  const box = await chart.boundingBox()
  if (box === null) {
    throw new Error('차트 영역을 찾을 수 없습니다.')
  }

  for (let attempt = 0; attempt < 6 && olderPageRequestCount === 0; attempt += 1) {
    const y = box.y + box.height / 2
    await page.mouse.move(box.x + 80, y)
    await page.mouse.down()
    await page.mouse.move(box.x + box.width - 80, y, { steps: 12 })
    await page.mouse.up()
  }
}

function writeJson(response: ServerResponse, statusCode: number, body: unknown) {
  writeCorsResponse(response, statusCode, {
    'Content-Type': 'application/json; charset=utf-8',
  })
  response.end(JSON.stringify(body))
}

function writeCorsResponse(
  response: ServerResponse,
  statusCode: number,
  headers: Record<string, string> = {},
) {
  response.writeHead(statusCode, {
    'Access-Control-Allow-Headers': 'Authorization, Content-Type, Idempotency-Key',
    'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
    'Access-Control-Allow-Origin': frontOrigin,
    ...headers,
  })
}
