import { request } from './httpClient'

export type MarketOrderSide = 'BUY' | 'SELL'

export interface MarketOrderCreateRequest {
  leverage: number
  margin: number
  side: MarketOrderSide
}

export interface MarketOrderResponse {
  assetSymbol: string
  executedPrice: number | string
  leverage: number
  liquidationPrice: number | string | null
  margin: number | string
  orderId: number
  orderStatus: string
  positionId: number
  positionSide: 'LONG' | 'SHORT'
  positionStatus: string
  profitRate: number | string | null
  quantity: number | string
  realizedPnl: number | string | null
  remainingMargin: number | string
  remainingQuantity: number | string
  side: MarketOrderSide
}

export async function createMarketOrder(
  requestBody: MarketOrderCreateRequest,
): Promise<MarketOrderResponse> {
  const response = await request<MarketOrderResponse>('/api/orders/market', {
    body: requestBody,
    method: 'POST',
  })

  return response.data
}

export async function closeAllMarketPosition(): Promise<MarketOrderResponse> {
  const response = await request<MarketOrderResponse>('/api/orders/market/close-all', {
    method: 'POST',
  })

  return response.data
}
