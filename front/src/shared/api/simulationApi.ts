import { request } from './httpClient'
import { withIdempotencyKey } from './idempotency'

export type SimulationAdvanceCount = 1 | 5 | 20 | 50 | 100
export type SimulationStatus = 'ACTIVE' | 'CLOSED'
export type AiReportStatus = 'PENDING' | 'COMPLETED' | 'FAILED'
export type AiReportGenerationState =
  | 'QUEUED'
  | 'GENERATING'
  | 'RETRY_WAITING'
  | 'COMPLETED'
  | 'FAILED'
export type AiReportRequestStatus =
  | 'ACCEPTED'
  | 'REJECTED_BUSY'
  | 'ALREADY_PENDING'
  | 'ALREADY_COMPLETED'
export const simulationTimeframes = ['1m', '5m', '15m', '30m', '1h', '6h', '1d'] as const
export type SimulationTimeframe = (typeof simulationTimeframes)[number]

export interface SimulationResponse {
  assetSymbol: string
  initialAsset: number | string
  simulationId: number
  status: SimulationStatus
}

export interface SimulationCandleResponse {
  closePrice: number | string
  closeTime?: string
  endSequence: number
  highPrice: number | string
  lowPrice: number | string
  openPrice: number | string
  openTime?: string
  sequence: number
  startSequence: number
  volume: number | string
}

export interface SimulationCandlesResponse {
  candlesByTimeframe: Record<SimulationTimeframe, SimulationCandleResponse[]>
}

export interface SimulationCandlePageResponse extends SimulationCandlesResponse {
  hasMore: boolean
  nextCursor: string | null
}

export interface SimulationHistoryCandleResponse {
  closePrice: number | string
  closeTime: string
  highPrice: number | string
  lowPrice: number | string
  openPrice: number | string
  openTime: string
  sequence: number
  volume: number | string
}

export interface SimulationHistoryCandlesResponse {
  candles: SimulationHistoryCandleResponse[]
  timeframe: SimulationTimeframe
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
  executedSequence: number | null
  leverage: number
  margin: number | string
  orderId: number
  orderType: string
  quantity: number | string
  side: 'BUY' | 'SELL'
  status: string
}

export interface SimulationPositionHistoryResponse {
  closedAt: string | null
  entryPrice: number | string
  exitPrice: number | string | null
  leverage: number
  margin: number | string
  openedAt: string
  positionId: number
  profitRate: number | string | null
  quantity: number | string
  realizedPnl: number | string | null
  side: 'LONG' | 'SHORT'
  status: string
}

export interface SimulationOrderHistoryResponse {
  cancelledAt: string | null
  executedAt: string | null
  executedPrice: number | string | null
  leverage: number
  limitPrice: number | string | null
  margin: number | string
  orderId: number
  orderType: string
  quantity: number | string
  side: 'BUY' | 'SELL'
  status: string
}

export interface SimulationDetailSimulationResponse {
  assetSymbol: string
  closedAt?: string | null
  endTime?: string | null
  finalAsset?: number | string | null
  initialAsset: number | string
  profitRate?: number | string | null
  simulationId: number
  startTime?: string | null
  status: SimulationStatus
}

export interface SimulationDetailResponse {
  orders: SimulationOrderHistoryResponse[]
  positions: SimulationPositionHistoryResponse[]
  simulation: SimulationDetailSimulationResponse
  stats: SimulationStatsSummaryResponse | null
}

export interface SimulationTradingResponse {
  account: SimulationTradingAccountResponse
  orders: SimulationTradingOrderResponse[]
  position: SimulationTradingPositionResponse | null
  positionHistory: SimulationPositionHistoryResponse[]
}

export interface SimulationAdvanceResponse extends SimulationCandlesResponse {
  trading: SimulationTradingResponse
}

export interface SimulationFinishResponse {
  aiReportRequestStatus?: AiReportRequestStatus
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

export interface AiReportRequestResponse {
  report: AiReportResponse | null
  requestStatus: AiReportRequestStatus
}

export interface SimulationStatsSummaryResponse {
  avgLeverage: number | string
  liquidationCount: number
  loseCount: number
  marketReturn: number | string
  maxLossAmount: number | string
  maxProfitAmount: number | string
  tradeCount: number
  winCount: number
}

export interface SimulationListItemResponse {
  assetSymbol: string
  closedAt?: string | null
  endTime?: string | null
  finalAsset?: number | string | null
  initialAsset: number | string
  profitRate?: number | string | null
  simulationId: number
  startTime?: string | null
  stats?: SimulationStatsSummaryResponse | null
  status: SimulationStatus
}

export interface SimulationListResponse {
  simulations: SimulationListItemResponse[]
}

export interface AiReportResponse {
  citations?: AiReportCitationResponse[]
  completedAt: string | null
  createdAt: string
  failureReason: string | null
  generationState: AiReportGenerationState
  overallAssessment: string | null
  overallHeadline: string | null
  schemaVersion: number | null
  simulationId: number
  status: AiReportStatus
  tradeEvaluations: AiTradeEvaluationResponse[]
  tradingPatternAnalysis: string | null
}

export interface AiTradeEvaluationResponse {
  assessment: string
  marketEventContext: string | null
  marketEventTitle: string | null
  oneLineAssessment: string
  positionId: number
  referenceBasis: string | null
  tradeNumber: number
}

export interface AiReportCitationResponse {
  contentAvailable: boolean
  documentType: string | null
  fileId: string
  filename: string | null
  language: string | null
  publishedAt: string | null
  publisher: string | null
  sourceUrl: string | null
  title: string | null
}

export interface AiReportSourceContentResponse {
  content: string
  fileId: string
  filename: string | null
  title: string | null
}

export const activeSimulationQueryKey = ['simulation', 'me', 'active'] as const
export const simulationHistoryQueryKey = ['simulation', 'me', 'history'] as const

export function simulationDetailQueryKey(simulationId: number) {
  return ['simulation', simulationId, 'detail'] as const
}

export function simulationCandlesQueryKey(simulationId: number) {
  return ['simulation', simulationId, 'candles'] as const
}

export function simulationTradingQueryKey(simulationId: number) {
  return ['simulation', simulationId, 'trading'] as const
}

export function simulationHistoryCandlesQueryKey(simulationId: number) {
  return ['simulation', simulationId, 'history-candles'] as const
}

export function aiReportQueryKey(simulationId: number) {
  return ['simulation', simulationId, 'ai-report'] as const
}

export async function getMyActiveSimulation(): Promise<SimulationResponse> {
  const response = await request<SimulationResponse>('/api/simulations/me/active')
  return response.data
}

export async function getMySimulations(): Promise<SimulationListResponse> {
  const response = await request<SimulationListResponse>('/api/simulations/me')
  return response.data
}

export async function getSimulationCandles(
  simulationId: number,
  before?: string,
  limit?: number,
): Promise<SimulationCandlePageResponse> {
  const searchParams = new URLSearchParams()
  if (before !== undefined) {
    searchParams.set('before', before)
  }
  if (limit !== undefined) {
    searchParams.set('limit', String(limit))
  }
  const query = searchParams.size > 0 ? `?${searchParams.toString()}` : ''
  const response = await request<SimulationCandlePageResponse>(
    `/api/simulations/${simulationId}/candles${query}`,
  )
  return response.data
}

export async function getSimulationTrading(
  simulationId: number,
): Promise<SimulationTradingResponse> {
  const response = await request<SimulationTradingResponse>(
    `/api/simulations/${simulationId}/trading`,
  )
  return response.data
}

export async function getSimulation(simulationId: number): Promise<SimulationDetailResponse> {
  const response = await request<SimulationDetailResponse>(`/api/simulations/${simulationId}`)
  return response.data
}

export async function getSimulationHistoryCandles(
  simulationId: number,
  timeframe: SimulationTimeframe,
): Promise<SimulationHistoryCandlesResponse> {
  const response = await request<SimulationHistoryCandlesResponse>(
    `/api/simulations/${simulationId}/candles?timeframe=${timeframe}`,
  )
  return response.data
}

export async function getSimulationHistoryCandlesByTimeframes(
  simulationId: number,
): Promise<SimulationCandlesResponse> {
  let firstError: unknown = null
  const entries = await Promise.all(
    simulationTimeframes.map(async (timeframe) => {
      try {
        const response = await getSimulationHistoryCandles(simulationId, timeframe)
        return [
          timeframe,
          response.candles.map((candle) => ({
            closePrice: candle.closePrice,
            closeTime: candle.closeTime,
            endSequence: candle.sequence,
            highPrice: candle.highPrice,
            lowPrice: candle.lowPrice,
            openPrice: candle.openPrice,
            openTime: candle.openTime,
            sequence: candle.sequence,
            startSequence: candle.sequence,
            volume: candle.volume,
          })),
        ] as const
      } catch (error) {
        firstError ??= error
        return [timeframe, []] as const
      }
    }),
  )

  if (entries.every(([, candles]) => candles.length === 0) && firstError !== null) {
    throw firstError
  }

  return {
    candlesByTimeframe: Object.fromEntries(entries) as Record<
      SimulationTimeframe,
      SimulationCandleResponse[]
    >,
  }
}

export async function advanceSimulation(
  simulationId: number,
  count: SimulationAdvanceCount,
): Promise<SimulationAdvanceResponse> {
  const response = await request<SimulationAdvanceResponse>(
    `/api/simulations/${simulationId}/advance`,
    {
      body: { count },
      headers: withIdempotencyKey(),
      method: 'POST',
    },
  )

  return response.data
}

export async function finishSimulation(simulationId: number): Promise<SimulationFinishResponse> {
  const response = await request<SimulationFinishResponse>(
    `/api/simulations/${simulationId}/finish`,
    {
      headers: withIdempotencyKey(),
      method: 'POST',
    },
  )

  return response.data
}

export async function createSimulation(): Promise<SimulationResponse> {
  const response = await request<SimulationResponse>('/api/simulations', {
    headers: withIdempotencyKey(),
    method: 'POST',
  })

  return response.data
}

export async function getAiReport(simulationId: number): Promise<AiReportResponse> {
  const response = await request<AiReportResponse>(`/api/simulations/${simulationId}/ai-report`)
  return response.data
}

export async function requestAiReport(simulationId: number): Promise<AiReportRequestResponse> {
  const response = await request<AiReportRequestResponse>(
    `/api/simulations/${simulationId}/ai-report`,
    {
      headers: withIdempotencyKey(),
      method: 'POST',
    },
  )
  return response.data
}

export async function getAiReportSourceContent(
  simulationId: number,
  fileId: string,
): Promise<AiReportSourceContentResponse> {
  const response = await request<AiReportSourceContentResponse>(
    `/api/simulations/${simulationId}/ai-report/citations/${encodeURIComponent(fileId)}/content`,
  )
  return response.data
}
