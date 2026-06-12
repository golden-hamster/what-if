import { type FormEvent, useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useParams } from 'react-router-dom'
import {
  closeAllMarketPosition,
  createMarketOrder,
  type MarketOrderResponse,
  type MarketOrderSide,
} from '../shared/api/orderApi'
import {
  changeMySimulationPlaybackSpeed,
  connectMySimulationStream,
  getMySimulationCandles,
  getMySimulationTrading,
  mySimulationCandlesQueryKey,
  mySimulationTradingQueryKey,
} from '../shared/api/simulationApi'
import type {
  SimulationCandleResponse,
  SimulationTradingOrderResponse,
  SimulationTradingPositionResponse,
} from '../shared/api/simulationApi'
import { ApiError } from '../shared/api/httpClient'
import { useAuth } from '../shared/auth/useAuth'

const candleLimit = 100
const timeframe = '1m'
const playbackSpeeds = [1, 5, 10, 30] as const
const leverageOptions = [1, 2, 5, 10, 20, 50, 100] as const

type ChartMode = 'candle' | 'line'
type StreamStatus = 'closed' | 'connecting' | 'error' | 'idle' | 'live' | 'retrying'

const priceFormatter = new Intl.NumberFormat('en-US', {
  maximumFractionDigits: 2,
  minimumFractionDigits: 2,
})

const volumeFormatter = new Intl.NumberFormat('en-US', {
  maximumFractionDigits: 4,
})

const numberFormatter = new Intl.NumberFormat('en-US', {
  maximumFractionDigits: 4,
})

const quantityFormatter = new Intl.NumberFormat('en-US', {
  maximumFractionDigits: 8,
})

const percentFormatter = new Intl.NumberFormat('en-US', {
  maximumFractionDigits: 2,
  minimumFractionDigits: 2,
  signDisplay: 'exceptZero',
})

const usdFormatter = new Intl.NumberFormat('en-US', {
  currency: 'USD',
  maximumFractionDigits: 2,
  minimumFractionDigits: 2,
  style: 'currency',
})

export function TradingPage() {
  const { simulationId } = useParams()
  const queryClient = useQueryClient()
  const { user } = useAuth()
  const [chartMode, setChartMode] = useState<ChartMode>('candle')
  const [leverage, setLeverage] = useState<number>(10)
  const [margin, setMargin] = useState<string>('1000')
  const [orderSide, setOrderSide] = useState<MarketOrderSide>('BUY')
  const [streamCandles, setStreamCandles] = useState<SimulationCandleResponse[]>([])
  const [streamError, setStreamError] = useState<string | null>(null)
  const [streamRequestKey, setStreamRequestKey] = useState(0)
  const [streamSpeed, setStreamSpeed] = useState<number>(1)
  const [streamStatus, setStreamStatus] = useState<StreamStatus>('idle')
  const [lastStreamTimeframe, setLastStreamTimeframe] = useState<string | null>(null)

  const candlesQuery = useQuery({
    queryFn: () => getMySimulationCandles({ limit: candleLimit, timeframe }),
    queryKey: mySimulationCandlesQueryKey({ limit: candleLimit, timeframe }),
    retry: false,
  })

  const tradingQuery = useQuery({
    queryFn: getMySimulationTrading,
    queryKey: mySimulationTradingQueryKey,
    retry: false,
  })

  const speedMutation = useMutation<void, Error, number>({
    mutationFn: changeMySimulationPlaybackSpeed,
    onSuccess: (_, speed) => {
      setStreamSpeed(speed)
    },
  })

  const orderMutation = useMutation<MarketOrderResponse, Error>({
    mutationFn: () =>
      createMarketOrder({
        leverage,
        margin: Number(margin),
        side: orderSide,
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: mySimulationTradingQueryKey })
    },
  })

  const closeAllMutation = useMutation<MarketOrderResponse, Error>({
    mutationFn: closeAllMarketPosition,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: mySimulationTradingQueryKey })
    },
  })

  useEffect(() => {
    if (candlesQuery.status !== 'success') {
      return
    }

    const controller = new AbortController()

    void connectMySimulationStream({
      onClose: () => {
        setStreamStatus('closed')
      },
      onError: (error) => {
        setStreamError(getErrorMessage(error))
        setStreamStatus('retrying')
      },
      onMessage: (response) => {
        setStreamError(null)
        setStreamSpeed(response.speed)
        setStreamStatus('live')
        setLastStreamTimeframe(response.timeframe)
        setStreamCandles((currentCandles) =>
          mergeCandles(currentCandles, response.candles).slice(-candleLimit),
        )
      },
      onOpen: () => {
        setStreamError(null)
        setStreamStatus('live')
      },
      signal: controller.signal,
    }).catch((error: unknown) => {
      if (!controller.signal.aborted) {
        setStreamError(getErrorMessage(error))
        setStreamStatus('error')
      }
    })

    return () => {
      controller.abort()
    }
  }, [candlesQuery.status, streamRequestKey])

  const candles = mergeCandles(candlesQuery.data?.candles ?? [], streamCandles).slice(-candleLimit)
  const summary = getCandleSummary(candles)
  const effectiveStreamStatus =
    candlesQuery.status === 'success' && streamStatus === 'idle' ? 'connecting' : streamStatus
  const marketStatus = getMarketStatus(candlesQuery.status, effectiveStreamStatus, candles.length)
  const speedErrorMessage = getNullableErrorMessage(speedMutation.error)
  const orderErrorMessage = getNullableErrorMessage(orderMutation.error)
  const closeAllErrorMessage = getNullableErrorMessage(closeAllMutation.error)
  const isSpeedControlDisabled = effectiveStreamStatus !== 'live' || speedMutation.isPending
  const currentTimeframe = lastStreamTimeframe ?? candlesQuery.data?.timeframe ?? timeframe
  const tradingState = tradingQuery.data
  const currentPosition = tradingState?.position ?? null
  const recentOrders = tradingState?.orders ?? []
  const marginValue = Number(margin)
  const isOrderDisabled =
    orderMutation.isPending ||
    tradingQuery.isLoading ||
    tradingQuery.isError ||
    !Number.isFinite(marginValue) ||
    marginValue <= 0
  const isCloseAllDisabled =
    currentPosition === null ||
    closeAllMutation.isPending ||
    orderMutation.isPending ||
    tradingQuery.isFetching ||
    tradingQuery.isError

  function handleSpeedChange(speed: number) {
    speedMutation.reset()
    speedMutation.mutate(speed)
  }

  function handleOrderSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()

    if (isOrderDisabled) {
      return
    }

    orderMutation.reset()
    orderMutation.mutate()
  }

  function handleCloseAll() {
    if (isCloseAllDisabled) {
      return
    }

    closeAllMutation.reset()
    closeAllMutation.mutate()
  }

  function handleReconnect() {
    setStreamError(null)
    setStreamStatus('connecting')
    setStreamRequestKey((currentKey) => currentKey + 1)
  }

  return (
    <main className="trading-terminal">
      <header className="terminal-topbar">
        <div className="brand-block">
          <span className="brand-mark" aria-hidden="true">
            WI
          </span>
          <div>
            <p className="eyebrow">USDT-M Futures Simulation</p>
            <h1>BTCUSDT Perpetual</h1>
            <span className="session-chip">Simulation #{simulationId}</span>
          </div>
        </div>
        <div className="terminal-ticker" aria-label="Market summary">
          <div>
            <span>Last</span>
            <strong>{formatPrice(summary.lastClose)}</strong>
          </div>
          <div data-tone={summary.changeTone}>
            <span>Change</span>
            <strong>{formatPercent(summary.changeRate)}</strong>
          </div>
          <div>
            <span>High</span>
            <strong>{formatPrice(summary.highPrice)}</strong>
          </div>
          <div>
            <span>Low</span>
            <strong>{formatPrice(summary.lowPrice)}</strong>
          </div>
          <div>
            <span>Volume</span>
            <strong>{formatVolume(summary.totalVolume)}</strong>
          </div>
        </div>
        <div className="action-row terminal-actions">
          <button
            className="ghost-button"
            disabled={candlesQuery.isFetching}
            onClick={() => void candlesQuery.refetch()}
            type="button"
          >
            Refresh
          </button>
          <Link className="secondary-action" to="/simulation">
            Simulation
          </Link>
        </div>
      </header>

      <section className="trading-layout futures-layout">
        <section className="market-panel terminal-panel">
          <div className="panel-header">
            <div>
              <span className="label">Market</span>
              <h2>BTCUSDT {currentTimeframe}</h2>
            </div>
            <span className="status-pill" data-tone={marketStatus.tone}>
              {marketStatus.label}
            </span>
          </div>

          {candlesQuery.isLoading ? <p className="status-message">캔들 조회 중</p> : null}

          {candlesQuery.isError ? (
            <div className="feedback-panel" role="alert">
              <strong>캔들 데이터를 불러오지 못했습니다.</strong>
              <p>{getErrorMessage(candlesQuery.error)}</p>
              <button
                className="secondary-action"
                onClick={() => void candlesQuery.refetch()}
                type="button"
              >
                다시 시도
              </button>
            </div>
          ) : null}

          {streamError !== null ? (
            <div className="feedback-panel stream-feedback" role="alert">
              <strong>시뮬레이션 스트림 상태를 확인해 주세요.</strong>
              <p>{streamError}</p>
              <button className="secondary-action" onClick={handleReconnect} type="button">
                스트림 다시 연결
              </button>
            </div>
          ) : null}

          {!candlesQuery.isLoading && !candlesQuery.isError && candles.length === 0 ? (
            <div className="empty-state">
              <strong>표시할 캔들이 없습니다.</strong>
              <p>시뮬레이션 캔들 데이터를 찾지 못했습니다.</p>
            </div>
          ) : null}

          {candles.length > 0 ? (
            <>
              <div className="market-workspace">
                <section className="chart-workbench">
                  <div className="chart-toolbar">
                    <div
                      className="segmented-control chart-mode"
                      role="tablist"
                      aria-label="Chart mode"
                    >
                      <button
                        aria-selected={chartMode === 'candle'}
                        onClick={() => setChartMode('candle')}
                        role="tab"
                        type="button"
                      >
                        Candle
                      </button>
                      <button
                        aria-selected={chartMode === 'line'}
                        onClick={() => setChartMode('line')}
                        role="tab"
                        type="button"
                      >
                        Line
                      </button>
                    </div>

                    <div className="speed-control" aria-label="Playback speed">
                      {playbackSpeeds.map((speed) => (
                        <button
                          aria-pressed={streamSpeed === speed}
                          disabled={isSpeedControlDisabled}
                          key={speed}
                          onClick={() => handleSpeedChange(speed)}
                          type="button"
                        >
                          {speed}x
                        </button>
                      ))}
                    </div>
                  </div>

                  {speedErrorMessage !== null ? (
                    <p className="error-message">{speedErrorMessage}</p>
                  ) : null}

                  <div
                    className="candle-chart"
                    aria-label={
                      chartMode === 'candle'
                        ? '최근 100개 캔들 OHLC 흐름'
                        : '최근 100개 캔들 종가 흐름'
                    }
                  >
                    <svg viewBox="0 0 640 240" role="img">
                      {chartMode === 'line' ? (
                        <>
                          <polyline points={getCloseLinePoints(candles)} />
                          {candles.length === 1 ? <circle cx="320" cy="120" r="5" /> : null}
                        </>
                      ) : (
                        getCandlestickElements(candles).map((candle) => (
                          <g key={candle.key}>
                            <line
                              className="candle-wick"
                              data-tone={candle.tone}
                              x1={candle.wickX}
                              x2={candle.wickX}
                              y1={candle.highY}
                              y2={candle.lowY}
                            />
                            <rect
                              className="candle-body"
                              data-tone={candle.tone}
                              height={candle.bodyHeight}
                              width={candle.width}
                              x={candle.x}
                              y={candle.bodyY}
                            />
                          </g>
                        ))
                      )}
                      {getVolumeBars(candles).map((bar) => (
                        <rect
                          className="volume-bar"
                          height={bar.height}
                          key={bar.key}
                          width={bar.width}
                          x={bar.x}
                          y={bar.y}
                        />
                      ))}
                    </svg>
                  </div>

                </section>

              </div>
            </>
          ) : null}
        </section>

        <aside className="detail-panel trading-side-panel terminal-panel order-terminal-panel">
          <section className="side-section">
            <div className="side-section-header">
              <div>
                <span className="label">Account</span>
                <h2>{user?.nickname ?? user?.username}</h2>
              </div>
              <button
                className="tiny-button"
                disabled={tradingQuery.isFetching}
                onClick={() => void tradingQuery.refetch()}
                type="button"
              >
                새로고침
              </button>
            </div>

            {tradingQuery.isLoading ? <p className="status-message">거래 상태 조회 중</p> : null}

            {tradingQuery.isError ? (
              <div className="feedback-panel compact-feedback" role="alert">
                <strong>거래 상태를 불러오지 못했습니다.</strong>
                <p>{getErrorMessage(tradingQuery.error)}</p>
              </div>
            ) : null}

            {tradingState !== undefined ? (
              <dl className="compact-list">
                <div>
                  <dt>Available</dt>
                  <dd>{formatUsd(tradingState.account.availableBalance)}</dd>
                </div>
                <div>
                  <dt>Locked</dt>
                  <dd>{formatUsd(tradingState.account.lockedBalance)}</dd>
                </div>
                <div>
                  <dt>Mode</dt>
                  <dd>One-way</dd>
                </div>
              </dl>
            ) : null}
          </section>

          <section className="side-section">
            <span className="label">Position</span>
            {tradingState?.position === null ? (
              <div className="inline-empty">
                <strong>OPEN 포지션 없음</strong>
                <p>시장가 주문을 넣으면 현재 포지션이 여기에 표시됩니다.</p>
              </div>
            ) : null}
            {currentPosition !== null ? (
              <>
                <PositionSnapshot position={currentPosition} />
                <button
                  className="close-position-button"
                  data-side={currentPosition.side}
                  disabled={isCloseAllDisabled}
                  onClick={handleCloseAll}
                  type="button"
                >
                  {closeAllMutation.isPending ? 'Closing' : `Close ${currentPosition.side}`}
                </button>
                {closeAllErrorMessage !== null ? (
                  <p className="error-message" role="alert">
                    {closeAllErrorMessage}
                  </p>
                ) : null}
              </>
            ) : null}
          </section>

          <form className="order-ticket" onSubmit={handleOrderSubmit}>
            <span className="label">Market Order</span>
            <div className="side-toggle" role="group" aria-label="주문 방향">
              <button
                aria-pressed={orderSide === 'BUY'}
                onClick={() => setOrderSide('BUY')}
                type="button"
              >
                BUY
              </button>
              <button
                aria-pressed={orderSide === 'SELL'}
                onClick={() => setOrderSide('SELL')}
                type="button"
              >
                SELL
              </button>
            </div>

            <label className="field-label order-field">
              Margin (USD)
              <input
                inputMode="decimal"
                min="0"
                onChange={(event) => setMargin(event.target.value)}
                placeholder="1000"
                step="0.00000001"
                type="number"
                value={margin}
              />
            </label>

            <div className="leverage-picker" aria-label="레버리지">
              {leverageOptions.map((option) => (
                <button
                  aria-pressed={leverage === option}
                  key={option}
                  onClick={() => setLeverage(option)}
                  type="button"
                >
                  {option}x
                </button>
              ))}
            </div>

            <button
              className="order-submit"
              data-side={orderSide}
              disabled={isOrderDisabled}
              type="submit"
            >
              {orderMutation.isPending ? 'Submitting' : `Market ${orderSide}`}
            </button>

            {orderErrorMessage !== null ? (
              <p className="error-message" role="alert">
                {orderErrorMessage}
              </p>
            ) : null}
          </form>
        </aside>

        <TradingDock orders={recentOrders} position={currentPosition} />
      </section>
    </main>
  )
}

interface CandleSummary {
  changeAmount: number | null
  changeRate: number | null
  changeTone: 'negative' | 'neutral' | 'positive'
  highPrice: number | null
  lastClose: number | null
  lowPrice: number | null
  totalVolume: number | null
}

interface VolumeBar {
  height: number
  key: number
  width: number
  x: number
  y: number
}

interface CandlestickElement {
  bodyHeight: number
  bodyY: number
  highY: number
  key: number
  lowY: number
  tone: 'negative' | 'positive'
  wickX: number
  width: number
  x: number
}

interface PositionSnapshotProps {
  position: SimulationTradingPositionResponse
}

interface TradingDockProps {
  orders: SimulationTradingOrderResponse[]
  position: SimulationTradingPositionResponse | null
}

function TradingDock({ orders, position }: TradingDockProps) {
  return (
    <section className="trading-dock terminal-panel">
      <div className="dock-tabs" role="tablist" aria-label="Trading state">
        <button aria-selected="true" role="tab" type="button">
          Positions ({position === null ? 0 : 1})
        </button>
        <button aria-selected="false" role="tab" type="button">
          Order History ({orders.length})
        </button>
      </div>

      <div className="dock-table-wrap">
        <table className="data-table dock-table">
          <thead>
            <tr>
              <th>Type</th>
              <th>Side</th>
              <th>Margin</th>
              <th>Qty</th>
              <th>Entry/Price</th>
              <th>Leverage</th>
              <th>PnL/Status</th>
              <th>Time</th>
            </tr>
          </thead>
          <tbody>
            {position === null ? null : (
              <tr>
                <td>Position</td>
                <td data-tone={position.side === 'LONG' ? 'positive' : 'negative'}>{position.side}</td>
                <td>{formatUsd(position.margin)}</td>
                <td>{formatNumber(position.quantity, 8)}</td>
                <td>{formatPrice(position.entryPrice)}</td>
                <td>{position.leverage}x</td>
                <td data-tone={getToneFromNumber(position.unrealizedPnl)}>
                  {formatUsd(position.unrealizedPnl)}
                </td>
                <td>-</td>
              </tr>
            )}
            {orders.map((order) => (
              <tr key={order.orderId}>
                <td>{order.orderType}</td>
                <td data-tone={order.side === 'BUY' ? 'positive' : 'negative'}>{order.side}</td>
                <td>{formatUsd(order.margin)}</td>
                <td>{formatNumber(order.quantity, 8)}</td>
                <td>{formatPrice(order.executedPrice)}</td>
                <td>{order.leverage}x</td>
                <td>{order.status}</td>
                <td>{formatDateTime(order.executedAt)}</td>
              </tr>
            ))}
            {position === null && orders.length === 0 ? (
              <tr>
                <td colSpan={8}>No position or order history yet.</td>
              </tr>
            ) : null}
          </tbody>
        </table>
      </div>
    </section>
  )
}

function PositionSnapshot({ position }: PositionSnapshotProps) {
  const pnlTone = getToneFromNumber(position.unrealizedPnl)

  return (
    <div className="position-snapshot" data-side={position.side}>
      <div className="position-heading">
        <strong>{position.side}</strong>
        <span>{position.status}</span>
      </div>
      <dl className="compact-list">
        <div>
          <dt>Quantity</dt>
          <dd>{formatNumber(position.quantity, 8)}</dd>
        </div>
        <div>
          <dt>Entry</dt>
          <dd>{formatPrice(position.entryPrice)}</dd>
        </div>
        <div>
          <dt>Liquidation</dt>
          <dd>{formatPrice(position.liquidationPrice)}</dd>
        </div>
        <div>
          <dt>Margin</dt>
          <dd>{formatUsd(position.margin)}</dd>
        </div>
        <div>
          <dt>Leverage</dt>
          <dd>{position.leverage}x</dd>
        </div>
        <div data-tone={pnlTone}>
          <dt>Unrealized PnL</dt>
          <dd>{formatUsd(position.unrealizedPnl)}</dd>
        </div>
        <div data-tone={pnlTone}>
          <dt>Profit rate</dt>
          <dd>{formatPercent(toNullableNumber(position.profitRate))}</dd>
        </div>
      </dl>
    </div>
  )
}

function mergeCandles(
  currentCandles: SimulationCandleResponse[],
  nextCandles: SimulationCandleResponse[],
): SimulationCandleResponse[] {
  const candlesBySequence = new Map<number, SimulationCandleResponse>()

  for (const candle of currentCandles) {
    candlesBySequence.set(candle.sequence, candle)
  }

  for (const candle of nextCandles) {
    candlesBySequence.set(candle.sequence, candle)
  }

  return Array.from(candlesBySequence.values()).sort(
    (left, right) => left.sequence - right.sequence,
  )
}

function getCandleSummary(candles: SimulationCandleResponse[]): CandleSummary {
  if (candles.length === 0) {
    return {
      changeAmount: null,
      changeRate: null,
      changeTone: 'neutral',
      highPrice: null,
      lastClose: null,
      lowPrice: null,
      totalVolume: null,
    }
  }

  const firstClose = toNumber(candles[0].closePrice)
  const lastCandle = candles[candles.length - 1]
  const lastClose = toNumber(lastCandle.closePrice)
  const highPrice = Math.max(...candles.map((candle) => toNumber(candle.highPrice)))
  const lowPrice = Math.min(...candles.map((candle) => toNumber(candle.lowPrice)))
  const totalVolume = candles.reduce((sum, candle) => sum + toNumber(candle.volume), 0)
  const changeAmount = lastClose - firstClose
  const changeRate = firstClose === 0 ? 0 : (changeAmount / firstClose) * 100

  return {
    changeAmount,
    changeRate,
    changeTone: changeAmount > 0 ? 'positive' : changeAmount < 0 ? 'negative' : 'neutral',
    highPrice,
    lastClose,
    lowPrice,
    totalVolume,
  }
}

function getCloseLinePoints(candles: SimulationCandleResponse[]): string {
  const width = 640
  const height = 180
  const padding = 18
  const prices = candles.map((candle) => toNumber(candle.closePrice))
  const min = Math.min(...prices)
  const max = Math.max(...prices)
  const range = max - min

  if (candles.length === 1) {
    return `${width / 2},${height / 2}`
  }

  return prices
    .map((price, index) => {
      const x = (index / (prices.length - 1)) * width
      const ratio = range === 0 ? 0.5 : (price - min) / range
      const y = height - padding - ratio * (height - padding * 2)

      return `${x.toFixed(2)},${y.toFixed(2)}`
    })
    .join(' ')
}

function getCandlestickElements(candles: SimulationCandleResponse[]): CandlestickElement[] {
  const width = 640
  const height = 180
  const padding = 18
  const highs = candles.map((candle) => toNumber(candle.highPrice))
  const lows = candles.map((candle) => toNumber(candle.lowPrice))
  const max = Math.max(...highs)
  const min = Math.min(...lows)
  const range = max - min
  const slotWidth = width / candles.length
  const candleWidth = Math.max(Math.min(slotWidth * 0.62, 10), 2)

  return candles.map((candle, index) => {
    const open = toNumber(candle.openPrice)
    const close = toNumber(candle.closePrice)
    const high = toNumber(candle.highPrice)
    const low = toNumber(candle.lowPrice)
    const openY = getPriceY(open, min, range, height, padding)
    const closeY = getPriceY(close, min, range, height, padding)
    const highY = getPriceY(high, min, range, height, padding)
    const lowY = getPriceY(low, min, range, height, padding)
    const wickX = slotWidth * index + slotWidth / 2
    const bodyY = Math.min(openY, closeY)

    return {
      bodyHeight: Math.max(Math.abs(openY - closeY), 1.5),
      bodyY,
      highY,
      key: candle.sequence,
      lowY,
      tone: close >= open ? 'positive' : 'negative',
      wickX,
      width: candleWidth,
      x: wickX - candleWidth / 2,
    }
  })
}

function getVolumeBars(candles: SimulationCandleResponse[]): VolumeBar[] {
  const width = 640
  const chartTop = 190
  const chartHeight = 36
  const volumes = candles.map((candle) => toNumber(candle.volume))
  const maxVolume = Math.max(...volumes, 1)
  const barGap = 2
  const barWidth = Math.max(width / candles.length - barGap, 1)

  return volumes.map((volume, index) => {
    const height = Math.max((volume / maxVolume) * chartHeight, 1)

    return {
      height,
      key: candles[index].sequence,
      width: barWidth,
      x: index * (width / candles.length),
      y: chartTop + chartHeight - height,
    }
  })
}

function getPriceY(
  price: number,
  min: number,
  range: number,
  height: number,
  padding: number,
): number {
  if (range === 0) {
    return height / 2
  }

  const ratio = (price - min) / range
  return height - padding - ratio * (height - padding * 2)
}

function getMarketStatus(
  queryStatus: 'error' | 'pending' | 'success',
  streamStatus: StreamStatus,
  candleCount: number,
): { label: string; tone: 'negative' | 'neutral' | 'positive' } {
  if (queryStatus === 'pending') {
    return { label: 'Loading', tone: 'neutral' }
  }

  if (queryStatus === 'error' || streamStatus === 'error') {
    return { label: 'Error', tone: 'negative' }
  }

  if (streamStatus === 'connecting') {
    return { label: 'Connecting', tone: 'neutral' }
  }

  if (streamStatus === 'retrying') {
    return { label: 'Reconnecting', tone: 'neutral' }
  }

  if (streamStatus === 'closed') {
    return { label: 'Paused', tone: 'neutral' }
  }

  if (candleCount === 0) {
    return { label: 'Empty', tone: 'neutral' }
  }

  return { label: 'Live', tone: 'positive' }
}

function formatPrice(value: number | string | null): string {
  const numericValue = toNullableNumber(value)
  return numericValue === null ? '-' : priceFormatter.format(numericValue)
}

function formatVolume(value: number | string | null): string {
  const numericValue = toNullableNumber(value)
  return numericValue === null ? '-' : volumeFormatter.format(numericValue)
}

function formatUsd(value: number | string | null): string {
  const numericValue = toNullableNumber(value)
  return numericValue === null ? '-' : usdFormatter.format(numericValue)
}

function formatNumber(value: number | string | null, maximumFractionDigits = 4): string {
  const numericValue = toNullableNumber(value)

  if (numericValue === null) {
    return '-'
  }

  return maximumFractionDigits === 8
    ? quantityFormatter.format(numericValue)
    : numberFormatter.format(numericValue)
}

function formatPercent(value: number | null): string {
  return value === null ? '-' : `${percentFormatter.format(value)}%`
}

function formatDateTime(value: string | null): string {
  if (value === null || value.length === 0) {
    return '-'
  }

  return value.replace('T', ' ')
}

function getToneFromNumber(value: number | string | null): 'negative' | 'neutral' | 'positive' {
  const numericValue = toNullableNumber(value)

  if (numericValue === null || numericValue === 0) {
    return 'neutral'
  }

  return numericValue > 0 ? 'positive' : 'negative'
}

function getNullableErrorMessage(error: unknown): string | null {
  return error === null ? null : getErrorMessage(error)
}

function getErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    return error.message
  }

  if (error instanceof Error) {
    return error.message
  }

  if (typeof error === 'string' && error.length > 0) {
    return error
  }

  return '요청을 처리하지 못했습니다.'
}

function toNullableNumber(value: number | string | null): number | null {
  if (value === null) {
    return null
  }

  const numericValue = toNumber(value)
  return Number.isFinite(numericValue) ? numericValue : null
}

function toNumber(value: number | string): number {
  return typeof value === 'number' ? value : Number(value)
}
