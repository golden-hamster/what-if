import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'
import type { IncomingMessage, ServerResponse } from 'node:http'
import { createServer } from 'node:http'

const mockApiPort = 18080
const frontOrigin = 'http://127.0.0.1:5173'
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

let playbackSpeed = 1
let nextSequence = 21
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

test.beforeEach(async () => {
  playbackSpeed = 1
  nextSequence = 21
})

test('SSE로 캔들을 수신하고 배속을 변경할 수 있다', async ({ page }) => {
  await page.addInitScript(authSessionScript)
  await page.goto('/trade/1')

  await expect(page.getByText('Live').first()).toBeVisible()
  await expect(page.getByText('시뮬레이션 #1')).toBeVisible()
  await expect(page.getByText('BTCUSDT 1m')).toBeVisible()
  const firstSequence = await getLastCloseSequence(page)

  await page.getByRole('button', { name: '5x' }).click()

  await expect(page.locator('.detail-panel').getByText('5x')).toBeVisible()
  await expect
    .poll(() => getLastCloseSequence(page))
    .toBeGreaterThan(firstSequence)
})

function handleRequest(request: IncomingMessage, response: ServerResponse) {
  const url = request.url ?? '/'

  if (request.method === 'OPTIONS') {
    writeCorsResponse(response, 204)
    response.end()
    return
  }

  if (request.method === 'GET' && url.startsWith('/api/simulations/me/candles')) {
    writeJson(response, 200, {
      code: 200,
      message: 'OK',
      data: {
        candles: Array.from({ length: 20 }, (_, index) => createCandle(index + 1)),
        timeframe: '1m',
      },
    })
    return
  }

  if (request.method === 'PATCH' && url === '/api/simulations/me/playback-speed') {
    let body = ''

    request.on('data', (chunk: Buffer) => {
      body += chunk.toString('utf8')
    })
    request.on('end', () => {
      const parsedBody = JSON.parse(body) as { speed?: unknown }
      playbackSpeed = typeof parsedBody.speed === 'number' ? parsedBody.speed : 1
      writeJson(response, 200, { code: 200, message: 'OK', data: null })
    })
    return
  }

  if (request.method === 'GET' && url === '/api/simulations/me/stream') {
    writeSseHeaders(response)

    const timer = setInterval(() => {
      const candles = Array.from({ length: playbackSpeed }, () => createCandle(nextSequence++))
      writeSseEvent(response, {
        code: 200,
        message: 'OK',
        data: {
          candles,
          speed: playbackSpeed,
          timeframe: '1m',
        },
      })
    }, 250)

    request.on('close', () => clearInterval(timer))
    return
  }

  writeJson(response, 404, { code: 404, message: 'NOT_FOUND', data: null })
}

function writeJson(response: ServerResponse, statusCode: number, body: unknown) {
  writeCorsResponse(response, statusCode, {
    'Content-Type': 'application/json; charset=utf-8',
  })
  response.end(JSON.stringify(body))
}

function writeSseHeaders(response: ServerResponse) {
  writeCorsResponse(response, 200, {
    'Cache-Control': 'no-cache',
    Connection: 'keep-alive',
    'Content-Type': 'text/event-stream; charset=utf-8',
  })
}

function writeCorsResponse(
  response: ServerResponse,
  statusCode: number,
  headers: Record<string, string> = {},
) {
  response.writeHead(statusCode, {
    'Access-Control-Allow-Headers': 'Authorization, Content-Type',
    'Access-Control-Allow-Methods': 'GET, PATCH, OPTIONS',
    'Access-Control-Allow-Origin': frontOrigin,
    ...headers,
  })
}

function writeSseEvent(response: ServerResponse, body: unknown) {
  response.write('event: candles\n')
  response.write(`data: ${JSON.stringify(body)}\n\n`)
}

function createCandle(sequence: number) {
  const openPrice = 42_000 + sequence * 18
  const closePrice = openPrice + 80

  return {
    closePrice: closePrice.toFixed(8),
    highPrice: (closePrice + 80).toFixed(8),
    lowPrice: (openPrice - 80).toFixed(8),
    openPrice: openPrice.toFixed(8),
    sequence,
    volume: (12 + sequence).toFixed(8),
  }
}

async function getLastCloseSequence(page: Page) {
  const text = await page.locator('.metric-tile').first().locator('small').innerText()
  const sequence = Number(text.replace('Seq ', ''))

  if (!Number.isFinite(sequence)) {
    throw new Error(`시퀀스를 읽지 못했습니다: ${text}`)
  }

  return sequence
}
