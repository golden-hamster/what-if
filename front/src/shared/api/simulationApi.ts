import {
  EventStreamContentType,
  fetchEventSource,
  type EventSourceMessage,
} from '@microsoft/fetch-event-source'
import { getAccessToken } from '../auth/authStorage'
import { API_BASE_URL, ApiError, request, type ApiResponse } from './httpClient'

export interface SimulationResponse {
  assetSymbol: string
  initialAsset: number | string
  simulationId: number
  speed: number
  status: string
}

export interface SimulationCandleResponse {
  closePrice: number | string
  highPrice: number | string
  lowPrice: number | string
  openPrice: number | string
  sequence: number
  volume: number | string
}

export interface SimulationCandlesResponse {
  candles: SimulationCandleResponse[]
  timeframe: string
}

export interface SimulationStreamResponse extends SimulationCandlesResponse {
  speed: number
}

export interface SimulationTradingAccountResponse {
  availableBalance: number | string
  lockedBalance: number | string
}

export interface SimulationTradingPositionResponse {
  entryPrice: number | string
  leverage: number
  liquidationPrice: number | string
  margin: number | string
  positionId: number
  profitRate: number | string
  quantity: number | string
  side: 'LONG' | 'SHORT'
  status: string
  unrealizedPnl: number | string
}

export interface SimulationTradingOrderResponse {
  executedAt: string | null
  executedPrice: number | string | null
  leverage: number
  margin: number | string
  orderId: number
  orderType: string
  quantity: number | string
  side: 'BUY' | 'SELL'
  status: string
}

export interface SimulationTradingResponse {
  account: SimulationTradingAccountResponse
  orders: SimulationTradingOrderResponse[]
  position: SimulationTradingPositionResponse | null
}

export interface SimulationCandlesRequest {
  limit?: number
  timeframe?: string
}

export interface SimulationStreamHandlers {
  onClose?: () => void
  onError?: (error: unknown) => void
  onMessage: (response: SimulationStreamResponse) => void
  onOpen?: () => void
  signal: AbortSignal
}

export const mySimulationQueryKey = ['simulation', 'me'] as const
export const mySimulationTradingQueryKey = ['simulation', 'me', 'trading'] as const

export function mySimulationCandlesQueryKey({
  limit = 100,
  timeframe = '1m',
}: SimulationCandlesRequest = {}) {
  return ['simulation', 'me', 'candles', timeframe, limit] as const
}

export async function getMySimulation(): Promise<SimulationResponse> {
  const response = await request<SimulationResponse>('/api/simulations/me')
  return response.data
}

export async function getMySimulationCandles({
  limit = 100,
  timeframe = '1m',
}: SimulationCandlesRequest = {}): Promise<SimulationCandlesResponse> {
  const params = new URLSearchParams({
    limit: String(limit),
    timeframe,
  })

  const response = await request<SimulationCandlesResponse>(
    `/api/simulations/me/candles?${params.toString()}`,
  )

  return response.data
}

export async function getMySimulationTrading(): Promise<SimulationTradingResponse> {
  const response = await request<SimulationTradingResponse>('/api/simulations/me/trading')
  return response.data
}

export async function createSimulation(): Promise<SimulationResponse> {
  const response = await request<SimulationResponse>('/api/simulations', {
    method: 'POST',
  })

  return response.data
}

export async function changeMySimulationPlaybackSpeed(speed: number): Promise<void> {
  await request<null>('/api/simulations/me/playback-speed', {
    body: { speed },
    method: 'PATCH',
  })
}

export async function connectMySimulationStream({
  onClose,
  onError,
  onMessage,
  onOpen,
  signal,
}: SimulationStreamHandlers): Promise<void> {
  const token = getAccessToken()

  if (token === null) {
    throw new ApiError('로그인이 필요합니다.', 401, null)
  }

  await fetchEventSource(`${API_BASE_URL}/api/simulations/me/stream`, {
    headers: {
      Authorization: `Bearer ${token}`,
    },
    onclose: () => {
      onClose?.()
    },
    onerror: (error) => {
      onError?.(error)

      if (error instanceof TypeError) {
        return 3000
      }

      throw error
    },
    onmessage: (event) => {
      if (event.event !== 'candles') {
        return
      }

      onMessage(parseStreamMessage(event))
    },
    onopen: async (response) => {
      const contentType = response.headers.get('content-type')

      if (response.ok && contentType?.startsWith(EventStreamContentType)) {
        onOpen?.()
        return
      }

      const errorBody = await getStreamErrorBody(response)

      throw new ApiError(errorBody.message, response.status, errorBody.body)
    },
    openWhenHidden: true,
    signal,
  })
}

function parseStreamMessage(event: EventSourceMessage): SimulationStreamResponse {
  const response = JSON.parse(event.data) as ApiResponse<SimulationStreamResponse>

  if (!isSimulationStreamResponse(response.data)) {
    throw new Error('시뮬레이션 스트림 응답 형식이 올바르지 않습니다.')
  }

  return response.data
}

async function getStreamErrorBody(response: Response): Promise<{ body: string | null; message: string }> {
  const text = await response.text().catch(() => '')

  if (text.length > 0) {
    return {
      body: text,
      message: text,
    }
  }

  return {
    body: null,
    message: response.statusText || '시뮬레이션 스트림에 연결하지 못했습니다.',
  }
}

function isSimulationStreamResponse(value: unknown): value is SimulationStreamResponse {
  if (typeof value !== 'object' || value === null) {
    return false
  }

  const candidate = value as Partial<SimulationStreamResponse>

  return (
    typeof candidate.timeframe === 'string' &&
    typeof candidate.speed === 'number' &&
    Array.isArray(candidate.candles)
  )
}
