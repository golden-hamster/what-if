import { request } from './httpClient'

export interface SimulationResponse {
  assetSymbol: string
  initialAsset: number | string
  simulationId: number
  speed: number
  status: string
}

export const mySimulationQueryKey = ['simulation', 'me'] as const

export async function getMySimulation(): Promise<SimulationResponse> {
  const response = await request<SimulationResponse>('/api/simulations/me')
  return response.data
}

export async function createSimulation(): Promise<SimulationResponse> {
  const response = await request<SimulationResponse>('/api/simulations', {
    method: 'POST',
  })

  return response.data
}
