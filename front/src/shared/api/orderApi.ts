import { request } from './httpClient'
import { withIdempotencyKey } from './idempotency'

export type MarketOrderSide = 'BUY' | 'SELL'

export interface MarketOrderCreateRequest {
  leverage: number
  margin: number
  side: MarketOrderSide
}

export interface LimitOrderCreateRequest extends MarketOrderCreateRequest {
  limitPrice: number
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

export interface LimitOrderResponse {
  assetSymbol: string
  cancelledAt: string | null
  executedAt: string | null
  leverage: number
  limitPrice: number | string
  margin: number | string
  orderId: number
  orderStatus: string
  quantity: number | string
  side: MarketOrderSide
}

export async function createMarketOrder(
  requestBody: MarketOrderCreateRequest,
): Promise<MarketOrderResponse> {
  const response = await request<MarketOrderResponse>('/api/orders/market', {
    body: requestBody,
    headers: withIdempotencyKey(),
    method: 'POST',
  })

  return response.data
}

export async function createLimitOrder(
  requestBody: LimitOrderCreateRequest,
): Promise<LimitOrderResponse> {
  const response = await request<LimitOrderResponse>('/api/orders/limit', {
    body: requestBody,
    headers: withIdempotencyKey(),
    method: 'POST',
  })

  return response.data
}

export async function cancelLimitOrder(orderId: number): Promise<LimitOrderResponse> {
  const response = await request<LimitOrderResponse>(`/api/orders/${orderId}/cancel`, {
    headers: withIdempotencyKey(),
    method: 'POST',
  })

  return response.data
}

export async function closeAllMarketPosition(): Promise<MarketOrderResponse> {
  const response = await request<MarketOrderResponse>('/api/orders/market/close-all', {
    headers: withIdempotencyKey(),
    method: 'POST',
  })

  return response.data
}
