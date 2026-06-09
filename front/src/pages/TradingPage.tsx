import { useEffect, useState } from 'react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router-dom'
import {
  changeMySimulationPlaybackSpeed,
  connectMySimulationStream,
  getMySimulationCandles,
  mySimulationCandlesQueryKey,
} from '../shared/api/simulationApi'
import type { SimulationCandleResponse } from '../shared/api/simulationApi'
import { ApiError } from '../shared/api/httpClient'
import { useAuth } from '../shared/auth/useAuth'

const candleLimit = 100
const timeframe = '1m'
const playbackSpeeds = [1, 5, 10, 30] as const

type ChartMode = 'candle' | 'line'
type StreamStatus = 'closed' | 'connecting' | 'error' | 'idle' | 'live' | 'retrying'

const priceFormatter = new Intl.NumberFormat('en-US', {
  maximumFractionDigits: 2,
  minimumFractionDigits: 2,
})

const volumeFormatter = new Intl.NumberFormat('en-US', {
  maximumFractionDigits: 4,
})

const percentFormatter = new Intl.NumberFormat('en-US', {
  maximumFractionDigits: 2,
  minimumFractionDigits: 2,
  signDisplay: 'exceptZero',
})

export function TradingPage() {
  const { simulationId } = useParams()
  const { user } = useAuth()
  const [chartMode, setChartMode] = useState<ChartMode>('candle')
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

  const speedMutation = useMutation<void, Error, number>({
    mutationFn: changeMySimulationPlaybackSpeed,
    onSuccess: (_, speed) => {
      setStreamSpeed(speed)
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
  const recentCandles = [...candles.slice(-12)].reverse()
  const effectiveStreamStatus =
    candlesQuery.status === 'success' && streamStatus === 'idle' ? 'connecting' : streamStatus
  const marketStatus = getMarketStatus(candlesQuery.status, effectiveStreamStatus, candles.length)
  const speedErrorMessage = getNullableErrorMessage(speedMutation.error)
  const isSpeedControlDisabled = effectiveStreamStatus !== 'live' || speedMutation.isPending
  const currentTimeframe = lastStreamTimeframe ?? candlesQuery.data?.timeframe ?? timeframe

  function handleSpeedChange(speed: number) {
    speedMutation.reset()
    speedMutation.mutate(speed)
  }

  function handleReconnect() {
    setStreamError(null)
    setStreamStatus('connecting')
    setStreamRequestKey((currentKey) => currentKey + 1)
  }

  return (
    <main className="app-shell">
      <header className="app-header">
        <div className="brand-block">
          <span className="brand-mark" aria-hidden="true">
            WI
          </span>
          <div>
            <p className="eyebrow">Trading</p>
            <h1>시뮬레이션 #{simulationId}</h1>
          </div>
        </div>
        <div className="action-row">
          <button
            className="ghost-button"
            disabled={candlesQuery.isFetching}
            onClick={() => void candlesQuery.refetch()}
            type="button"
          >
            캔들 새로고침
          </button>
          <Link className="secondary-action" to="/simulation">
            진입 화면
          </Link>
        </div>
      </header>

      <section className="trading-layout">
        <section className="market-panel">
          <div className="panel-header">
            <div>
              <span className="label">Market</span>
              <h2>BTCUSDT {currentTimeframe}</h2>
            </div>
            <span className="status-pill" data-tone={marketStatus.tone}>
              {marketStatus.label}
            </span>
          </div>

          <div className="market-grid">
            <div className="metric-tile">
              <span>Last close</span>
              <strong>{formatPrice(summary.lastClose)}</strong>
              <small>Seq {summary.lastSequence ?? '-'}</small>
            </div>
            <div className="metric-tile" data-tone={summary.changeTone}>
              <span>Change</span>
              <strong>{formatPercent(summary.changeRate)}</strong>
              <small>{formatPrice(summary.changeAmount)}</small>
            </div>
            <div className="metric-tile">
              <span>Range</span>
              <strong>{formatPrice(summary.highPrice)}</strong>
              <small>Low {formatPrice(summary.lowPrice)}</small>
            </div>
            <div className="metric-tile" data-tone="accent">
              <span>Playback</span>
              <strong>{streamSpeed}x</strong>
              <small>{effectiveStreamStatus === 'live' ? 'Streaming' : marketStatus.label}</small>
            </div>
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
              <div className="chart-toolbar">
                <div className="segmented-control chart-mode" role="tablist" aria-label="Chart mode">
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

              <div className="candle-table-wrap">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Seq</th>
                      <th>Open</th>
                      <th>High</th>
                      <th>Low</th>
                      <th>Close</th>
                      <th>Volume</th>
                    </tr>
                  </thead>
                  <tbody>
                    {recentCandles.map((candle) => (
                      <tr key={candle.sequence}>
                        <td>{candle.sequence}</td>
                        <td>{formatPrice(candle.openPrice)}</td>
                        <td>{formatPrice(candle.highPrice)}</td>
                        <td>{formatPrice(candle.lowPrice)}</td>
                        <td>{formatPrice(candle.closePrice)}</td>
                        <td>{formatVolume(candle.volume)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          ) : null}
        </section>

        <aside className="detail-panel">
          <span className="label">Session</span>
          <h2>{user?.nickname ?? user?.username}</h2>
          <dl>
            <div>
              <dt>Market</dt>
              <dd>BTCUSDT</dd>
            </div>
            <div>
              <dt>Timeframe</dt>
              <dd>{currentTimeframe}</dd>
            </div>
            <div>
              <dt>Connection</dt>
              <dd>{marketStatus.label}</dd>
            </div>
            <div>
              <dt>Playback</dt>
              <dd>{streamSpeed}x</dd>
            </div>
            <div>
              <dt>Candles</dt>
              <dd>{candles.length}</dd>
            </div>
            <div>
              <dt>Mode</dt>
              <dd>One-way</dd>
            </div>
            <div>
              <dt>Leverage</dt>
              <dd>1x to 100x</dd>
            </div>
          </dl>
        </aside>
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
  lastSequence: number | null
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
      lastSequence: null,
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
    lastSequence: lastCandle.sequence,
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

function formatPercent(value: number | null): string {
  return value === null ? '-' : `${percentFormatter.format(value)}%`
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
