import { lazy, Suspense, type FormEvent, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import {
  closeAllMarketPosition,
  createMarketOrder,
  type MarketOrderResponse,
  type MarketOrderSide,
} from '../shared/api/orderApi'
import {
  activeSimulationQueryKey,
  advanceMySimulation,
  finishMySimulation,
  getMyActiveSimulation,
  getMySimulationCandles,
  getMySimulationTrading,
  mySimulationCandlesQueryKey,
  mySimulationTradingQueryKey,
} from '../shared/api/simulationApi'
import type {
  SimulationAdvanceCount,
  SimulationAdvanceResponse,
  SimulationCandleResponse,
  SimulationFinishResponse,
  SimulationResponse,
  SimulationTradingPositionResponse,
  SimulationTradingResponse,
} from '../shared/api/simulationApi'
import { ApiError } from '../shared/api/httpClient'
import { useAuth } from '../shared/auth/useAuth'
import { UserMenu } from '../shared/components/UserMenu'

const candleLimit = 100
const timeframe = '1m'
const advanceCounts = [1, 5, 20, 50, 100] as const
const leverageOptions = [1, 2, 5, 10, 20, 50, 100] as const
const TradingChart = lazy(() =>
  import('./TradingChart').then((module) => ({ default: module.TradingChart })),
)

type ChartMode = 'candle' | 'line'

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
  const [selectedAdvanceCount, setSelectedAdvanceCount] = useState<SimulationAdvanceCount>(1)
  const [leverage, setLeverage] = useState<number>(10)
  const [margin, setMargin] = useState<string>('1000')
  const [orderSide, setOrderSide] = useState<MarketOrderSide>('BUY')
  const [advancedCandles, setAdvancedCandles] = useState<SimulationCandleResponse[]>([])
  const [isFinishConfirmOpen, setIsFinishConfirmOpen] = useState(false)

  const simulationQuery = useQuery({
    queryFn: getMyActiveSimulation,
    queryKey: activeSimulationQueryKey,
    retry: false,
  })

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

  const advanceMutation = useMutation<SimulationAdvanceResponse, Error, SimulationAdvanceCount>({
    mutationFn: advanceMySimulation,
    onSuccess: (response) => {
      setAdvancedCandles((currentCandles) =>
        mergeCandles(currentCandles, response.candles).slice(-candleLimit),
      )
      queryClient.setQueryData<SimulationTradingResponse>(
        mySimulationTradingQueryKey,
        response.trading,
      )
    },
  })

  const finishMutation = useMutation<SimulationFinishResponse, Error>({
    mutationFn: finishMySimulation,
    onSuccess: (response) => {
      setIsFinishConfirmOpen(false)
      queryClient.setQueryData<SimulationResponse | undefined>(
        activeSimulationQueryKey,
        (currentSimulation) =>
          currentSimulation === undefined
            ? currentSimulation
            : { ...currentSimulation, status: response.status },
      )
      void queryClient.invalidateQueries({ queryKey: mySimulationTradingQueryKey })
    },
    onError: () => {
      setIsFinishConfirmOpen(false)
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

  const finishResult = finishMutation.data ?? null
  const isSimulationClosed =
    finishResult?.status === 'CLOSED' || simulationQuery.data?.status === 'CLOSED'
  const candles = mergeCandles(candlesQuery.data?.candles ?? [], advancedCandles).slice(-candleLimit)
  const advanceErrorMessage = getNullableErrorMessage(advanceMutation.error)
  const orderErrorMessage = getNullableErrorMessage(orderMutation.error)
  const closeAllErrorMessage = getNullableErrorMessage(closeAllMutation.error)
  const finishErrorMessage = getNullableErrorMessage(finishMutation.error)
  const isAdvanceDisabled =
    isSimulationClosed ||
    candlesQuery.isLoading ||
    candlesQuery.isError ||
    advanceMutation.isPending
  const currentTimeframe = advanceMutation.data?.timeframe ?? candlesQuery.data?.timeframe ?? timeframe
  const tradingState = tradingQuery.data
  const currentPosition = tradingState?.position ?? null
  const marginValue = Number(margin)
  const isOrderDisabled =
    isSimulationClosed ||
    orderMutation.isPending ||
    tradingQuery.isLoading ||
    tradingQuery.isError ||
    !Number.isFinite(marginValue) ||
    marginValue <= 0
  const isCloseAllDisabled =
    isSimulationClosed ||
    currentPosition === null ||
    closeAllMutation.isPending ||
    orderMutation.isPending ||
    tradingQuery.isFetching ||
    tradingQuery.isError
  const isFinishDisabled =
    isSimulationClosed ||
    finishMutation.isPending ||
    simulationQuery.isLoading ||
    simulationQuery.isError

  function handleAdvance() {
    if (isAdvanceDisabled) {
      return
    }

    advanceMutation.reset()
    advanceMutation.mutate(selectedAdvanceCount)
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

  function handleOpenFinishConfirm() {
    if (isFinishDisabled) {
      return
    }

    setIsFinishConfirmOpen(true)
  }

  function handleCloseFinishConfirm() {
    if (!finishMutation.isPending) {
      setIsFinishConfirmOpen(false)
    }
  }

  function handleConfirmFinish() {
    if (isFinishDisabled) {
      return
    }

    finishMutation.reset()
    finishMutation.mutate()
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
            <button
              className="finish-button panel-finish-button"
              disabled={isFinishDisabled}
              onClick={handleOpenFinishConfirm}
              type="button"
            >
              {isSimulationClosed
                ? 'Simulation Closed'
                : finishMutation.isPending
                  ? 'Finishing'
                  : 'Finish Simulation'}
            </button>
          </div>

          {candlesQuery.isLoading ? <p className="status-message">캔들 조회 중</p> : null}

          {finishErrorMessage !== null ? (
            <p className="error-message" role="alert">
              {finishErrorMessage}
            </p>
          ) : null}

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

          {!candlesQuery.isLoading && !candlesQuery.isError && candles.length === 0 ? (
            <div className="empty-state">
              <strong>표시할 캔들이 없습니다.</strong>
              <p>시뮬레이션 캔들 데이터를 찾지 못했습니다.</p>
            </div>
          ) : null}

          {candles.length > 0 ? (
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

                  <div className="advance-actions">
                    <div
                      className="advance-control"
                      role="radiogroup"
                      aria-label="진행 캔들 수"
                    >
                      {advanceCounts.map((count) => (
                        <button
                          aria-checked={selectedAdvanceCount === count}
                          disabled={isSimulationClosed || advanceMutation.isPending}
                          key={count}
                          onClick={() => setSelectedAdvanceCount(count)}
                          role="radio"
                          type="button"
                        >
                          {count}개
                        </button>
                      ))}
                    </div>
                    <button
                      className="advance-submit"
                      disabled={isAdvanceDisabled}
                      onClick={handleAdvance}
                      type="button"
                    >
                      {advanceMutation.isPending ? '진행 중' : '진행'}
                    </button>
                  </div>
                </div>

                {advanceErrorMessage !== null ? (
                  <p className="error-message" role="alert">
                    {advanceErrorMessage}
                  </p>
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
                <div>
                  <dt>Status</dt>
                  <dd>{isSimulationClosed ? 'Closed' : 'Active'}</dd>
                </div>
              </dl>
            ) : null}
          </section>

          {finishResult !== null ? (
            <section className="side-section finish-section">
              <div className="side-section-header">
                <div>
                  <span className="label">Simulation</span>
                  <h2>Closed</h2>
                </div>
              </div>
              <dl className="compact-list finish-summary">
                <div>
                  <dt>Final Asset</dt>
                  <dd>{formatUsd(finishResult.finalAsset)}</dd>
                </div>
                <div data-tone={getToneFromNumber(finishResult.profitRate)}>
                  <dt>Profit Rate</dt>
                  <dd>{formatPercent(toNullableNumber(finishResult.profitRate))}</dd>
                </div>
                <div>
                  <dt>Closed At</dt>
                  <dd>{formatDateTime(finishResult.closedAt)}</dd>
                </div>
              </dl>
            </section>
          ) : null}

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
              {isSimulationClosed
                ? 'Simulation Closed'
                : orderMutation.isPending
                  ? 'Submitting'
                  : `Market ${orderSide}`}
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
          isSimulationClosed={isSimulationClosed}
          onCloseAll={handleCloseAll}
          position={currentPosition}
        />
      </section>

      {isFinishConfirmOpen ? (
        <FinishSimulationModal
          isPending={finishMutation.isPending}
          onCancel={handleCloseFinishConfirm}
          onConfirm={handleConfirmFinish}
        />
      ) : null}
    </main>
  )
}

interface FinishSimulationModalProps {
  isPending: boolean
  onCancel: () => void
  onConfirm: () => void
}

function FinishSimulationModal({
  isPending,
  onCancel,
  onConfirm,
}: FinishSimulationModalProps) {
  return (
    <div className="modal-backdrop" role="presentation">
      <section
        aria-labelledby="finish-simulation-title"
        aria-modal="true"
        className="confirm-modal"
        role="dialog"
      >
        <div className="confirm-modal-header">
          <span className="label">Simulation</span>
          <h2 id="finish-simulation-title">시뮬레이션을 종료할까요?</h2>
        </div>

        <p>
          종료하면 더 이상 캔들을 진행하거나 주문할 수 없습니다. 열린 포지션이 있다면
          종료되지 않으니 먼저 포지션을 정리해 주세요.
        </p>

        <div className="confirm-modal-actions">
          <button
            className="modal-secondary-button"
            disabled={isPending}
            onClick={onCancel}
            type="button"
          >
            취소
          </button>
          <button
            className="modal-primary-button"
            disabled={isPending}
            onClick={onConfirm}
            type="button"
          >
            {isPending ? '종료 중' : '종료'}
          </button>
        </div>
      </section>
    </div>
  )
}

interface TradingDockProps {
  closeAllErrorMessage: string | null
  isCloseAllDisabled: boolean
  isCloseAllPending: boolean
  isSimulationClosed: boolean
  onCloseAll: () => void
  position: SimulationTradingPositionResponse | null
}

function TradingDock({
  closeAllErrorMessage,
  isCloseAllDisabled,
  isCloseAllPending,
  isSimulationClosed,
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
                <td data-tone={position.side === 'LONG' ? 'positive' : 'negative'}>
                  {position.side}
                </td>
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
                    {isSimulationClosed ? 'Closed' : isCloseAllPending ? 'Closing' : 'Close'}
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

function formatDateTime(value: string | null): string {
  if (value === null || value.length === 0) {
    return '-'
  }

  const date = new Date(value)

  if (Number.isNaN(date.getTime())) {
    return value
  }

  return date.toLocaleString('ko-KR', {
    dateStyle: 'medium',
    timeStyle: 'short',
  })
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
