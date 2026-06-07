import { request } from './httpClient'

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

export interface SimulationCandlesRequest {
  limit?: number
  timeframe?: string
}

export const mySimulationQueryKey = ['simulation', 'me'] as const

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

export async function createSimulation(): Promise<SimulationResponse> {
  const response = await request<SimulationResponse>('/api/simulations', {
    method: 'POST',
  })

  return response.data
}
