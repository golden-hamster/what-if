import { lazy, Suspense, type FormEvent, useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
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
  SimulationTradingPositionResponse,
} from '../shared/api/simulationApi'
import { ApiError } from '../shared/api/httpClient'
import { useAuth } from '../shared/auth/useAuth'
import { UserMenu } from '../shared/components/UserMenu'

const candleLimit = 100
const timeframe = '1m'
const playbackSpeeds = [1, 5, 10, 30] as const
const leverageOptions = [1, 2, 5, 10, 20, 50, 100] as const
const TradingChart = lazy(() =>
  import('./TradingChart').then((module) => ({ default: module.TradingChart })),
)

type ChartMode = 'candle' | 'line'
type StreamStatus = 'closed' | 'connecting' | 'error' | 'idle' | 'live' | 'retrying'

const priceFormatter = new Intl.NumberFormat('en-US', {
  maximumFractionDigits: 2,
  minimumFractionDigits: 2,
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
        <Link className="brand-block terminal-brand" to="/">
          <span className="brand-wordmark">What If</span>
        </Link>
        <UserMenu />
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

                  <Suspense
                    fallback={
                      <div
                        aria-label="차트 로딩 중"
                        className="candle-chart trading-view-chart chart-loading"
                      />
                    }
                  >
                    <TradingChart candles={candles} mode={chartMode} />
                  </Suspense>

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

        <TradingDock
          closeAllErrorMessage={closeAllErrorMessage}
          isCloseAllDisabled={isCloseAllDisabled}
          isCloseAllPending={closeAllMutation.isPending}
          onCloseAll={handleCloseAll}
          position={currentPosition}
        />
      </section>
    </main>
  )
}

interface TradingDockProps {
  closeAllErrorMessage: string | null
  isCloseAllDisabled: boolean
  isCloseAllPending: boolean
  onCloseAll: () => void
  position: SimulationTradingPositionResponse | null
}

function TradingDock({
  closeAllErrorMessage,
  isCloseAllDisabled,
  isCloseAllPending,
  onCloseAll,
  position,
}: TradingDockProps) {
  return (
    <section className="trading-dock terminal-panel">
      <div className="dock-tabs" role="tablist" aria-label="Trading state">
        <button aria-selected="true" role="tab" type="button">
          Positions ({position === null ? 0 : 1})
        </button>
      </div>

      <div className="dock-table-wrap">
        <table className="data-table dock-table">
          <thead>
            <tr>
              <th>Side</th>
              <th>Margin</th>
              <th>Qty</th>
              <th>Entry</th>
              <th>Leverage</th>
              <th>Unrealized PnL</th>
              <th>Profit Rate</th>
              <th>Liquidation</th>
              <th>Status</th>
              <th>Action</th>
            </tr>
          </thead>
          <tbody>
            {position === null ? null : (
              <tr>
                <td data-tone={position.side === 'LONG' ? 'positive' : 'negative'}>{position.side}</td>
                <td>{formatUsd(position.margin)}</td>
                <td>{formatNumber(position.quantity, 8)}</td>
                <td>{formatPrice(position.entryPrice)}</td>
                <td>{position.leverage}x</td>
                <td data-tone={getToneFromNumber(position.unrealizedPnl)}>
                  {formatUsd(position.unrealizedPnl)}
                </td>
                <td data-tone={getToneFromNumber(position.profitRate)}>
                  {formatPercent(toNullableNumber(position.profitRate))}
                </td>
                <td>{formatPrice(position.liquidationPrice)}</td>
                <td>{position.status}</td>
                <td>
                  <button
                    className="dock-close-button"
                    data-side={position.side}
                    disabled={isCloseAllDisabled}
                    onClick={onCloseAll}
                    type="button"
                  >
                    {isCloseAllPending ? 'Closing' : 'Close'}
                  </button>
                </td>
              </tr>
            )}
            {position === null ? (
              <tr>
                <td colSpan={10}>현재 보유 중인 포지션이 없습니다.</td>
              </tr>
            ) : null}
          </tbody>
        </table>
      </div>
      {closeAllErrorMessage !== null ? (
        <p className="error-message dock-error" role="alert">
          {closeAllErrorMessage}
        </p>
      ) : null}
    </section>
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
