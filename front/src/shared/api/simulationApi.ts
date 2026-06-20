import { request } from './httpClient'

export type SimulationAdvanceCount = 1 | 5 | 20 | 50 | 100
export type SimulationStatus = 'ACTIVE' | 'CLOSED'

export interface SimulationResponse {
  assetSymbol: string
  initialAsset: number | string
  simulationId: number
  status: SimulationStatus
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

export interface SimulationAdvanceResponse extends SimulationCandlesResponse {
  trading: SimulationTradingResponse
}

export interface SimulationFinishResponse {
  assetSymbol: string
  closedAt: string
  endTime: string
  finalAsset: number | string
  initialAsset: number | string
  profitRate: number | string
  simulationId: number
  startTime: string
  status: SimulationStatus
}

export interface SimulationCandlesRequest {
  limit?: number
  timeframe?: string
}

export const activeSimulationQueryKey = ['simulation', 'me', 'active'] as const
export const mySimulationTradingQueryKey = ['simulation', 'me', 'trading'] as const

export function mySimulationCandlesQueryKey({
  limit = 100,
  timeframe = '1m',
}: SimulationCandlesRequest = {}) {
  return ['simulation', 'me', 'candles', timeframe, limit] as const
}

export async function getMyActiveSimulation(): Promise<SimulationResponse> {
  const response = await request<SimulationResponse>('/api/simulations/me/active')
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

export async function advanceMySimulation(
  count: SimulationAdvanceCount,
): Promise<SimulationAdvanceResponse> {
  const response = await request<SimulationAdvanceResponse>('/api/simulations/me/advance', {
    body: { count },
    method: 'POST',
  })

  return response.data
}

export async function finishMySimulation(): Promise<SimulationFinishResponse> {
  const response = await request<SimulationFinishResponse>('/api/simulations/me/finish', {
    method: 'POST',
  })

  return response.data
}

export async function createSimulation(): Promise<SimulationResponse> {
  const response = await request<SimulationResponse>('/api/simulations', {
    method: 'POST',
  })

  return response.data
}
