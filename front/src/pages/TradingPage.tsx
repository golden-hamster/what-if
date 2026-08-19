import {
  lazy,
  Suspense,
  type CSSProperties,
  type FormEvent,
  useRef,
  useState,
} from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useParams } from 'react-router-dom'
import {
  closeAllMarketPosition,
  createMarketOrder,
  type MarketOrderResponse,
  type MarketOrderSide,
} from '../shared/api/orderApi'
import {
  activeSimulationQueryKey,
  aiReportQueryKey,
  advanceSimulation,
  finishSimulation,
  getSimulationCandles,
  getSimulationTrading,
  getSimulation,
  getAiReport,
  getSimulationHistoryCandlesByTimeframes,
  simulationCandlesQueryKey,
  simulationDetailQueryKey,
  simulationHistoryCandlesQueryKey,
  simulationTradingQueryKey,
  simulationTimeframes,
} from '../shared/api/simulationApi'
import type {
  SimulationAdvanceCount,
  AiTradeEvaluationResponse,
  SimulationAdvanceResponse,
  SimulationCandlePageResponse,
  SimulationCandleResponse,
  SimulationCandlesResponse,
  SimulationDetailResponse,
  SimulationFinishResponse,
  SimulationPositionHistoryResponse,
  SimulationResponse,
  SimulationTimeframe,
  SimulationTradingOrderResponse,
  SimulationTradingPositionResponse,
  SimulationTradingResponse,
} from '../shared/api/simulationApi'
import { ApiError } from '../shared/api/httpClient'
import { AiReportPanel } from '../shared/components/AiReportPanel'
import { UserMenu } from '../shared/components/UserMenu'

const defaultTimeframe = '1m'
const timeframeOptions = simulationTimeframes
const advanceCounts = [1, 5, 20, 50, 100] as const
const leverageOptions = [1, 2, 5, 10, 20, 50, 100] as const
const fallbackMarginSliderMax = 100000
const marginSliderMin = 0
const minimumMarginSliderMax = 1
const emptyTradingOrders: SimulationTradingOrderResponse[] = []
const emptyPositionHistory: SimulationPositionHistoryResponse[] = []
const emptyTradeEvaluations: AiTradeEvaluationResponse[] = []
const aiReportRefetchIntervalMs = 3000
const TradingChart = lazy(() =>
  import('./TradingChart').then((module) => ({ default: module.TradingChart })),
)

type ChartMode = 'candle' | 'line'
type TradingDockTab = 'open-orders' | 'order-history' | 'position-history' | 'positions' | 'trade-history'
type TradingDockTabItem = { id: TradingDockTab; label: string }
type OlderCandlePageRequest = {
  cursor: string
  requestKey: string
  simulationId: number
}

const tradingDockTabs: TradingDockTabItem[] = [
  { id: 'positions', label: 'Positions' },
  { id: 'open-orders', label: 'Open Orders' },
  { id: 'order-history', label: 'Order History' },
  { id: 'trade-history', label: 'Trade History' },
  { id: 'position-history', label: 'Position History' },
]
const resultTradingDockTabs = tradingDockTabs.filter(
  (tab) => tab.id !== 'positions' && tab.id !== 'open-orders',
)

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
  const requestedCandlePageKeysRef = useRef(new Set<string>())
  const { simulationId } = useParams()
  const routeSimulationId = parseSimulationId(simulationId)
  const [chartMode, setChartMode] = useState<ChartMode>('candle')
  const [selectedTimeframe, setSelectedTimeframe] = useState<SimulationTimeframe>(defaultTimeframe)
  const [selectedAdvanceCount, setSelectedAdvanceCount] = useState<SimulationAdvanceCount>(1)
  const [leverage, setLeverage] = useState<number>(10)
  const [margin, setMargin] = useState<string>('1000')
  const [orderSide, setOrderSide] = useState<MarketOrderSide>('BUY')
  const [activeDockTab, setActiveDockTab] = useState<TradingDockTab>('positions')
  const [isFinishConfirmOpen, setIsFinishConfirmOpen] = useState(false)

  const simulationDetailQuery = useQuery({
    enabled: routeSimulationId !== null,
    queryFn: () => getSimulation(routeSimulationId ?? 0),
    queryKey:
      routeSimulationId === null
        ? ['simulation', 'invalid-detail']
        : simulationDetailQueryKey(routeSimulationId),
    retry: false,
  })

  const isHistorySimulation = simulationDetailQuery.data?.simulation.status === 'CLOSED'
  const isActiveSimulation = simulationDetailQuery.data?.simulation.status === 'ACTIVE'
  const activeCandlesQueryKey =
    routeSimulationId === null
      ? ['simulation', 'invalid-candles']
      : simulationCandlesQueryKey(routeSimulationId)
  const activeTradingQueryKey =
    routeSimulationId === null
      ? ['simulation', 'invalid-trading']
      : simulationTradingQueryKey(routeSimulationId)

  const activeCandlesQuery = useQuery({
    enabled: routeSimulationId !== null && isActiveSimulation,
    queryFn: () => getSimulationCandles(getRequiredSimulationId(routeSimulationId)),
    queryKey: activeCandlesQueryKey,
    retry: false,
  })

  const historyCandlesQuery = useQuery({
    enabled: routeSimulationId !== null && isHistorySimulation,
    queryFn: () => getSimulationHistoryCandlesByTimeframes(routeSimulationId ?? 0),
    queryKey:
      routeSimulationId === null
        ? ['simulation', 'invalid-history-candles']
        : simulationHistoryCandlesQueryKey(routeSimulationId),
    retry: false,
  })

  const activeTradingQuery = useQuery({
    enabled: routeSimulationId !== null && isActiveSimulation,
    queryFn: () => getSimulationTrading(getRequiredSimulationId(routeSimulationId)),
    queryKey: activeTradingQueryKey,
    retry: false,
  })

  const advanceMutation = useMutation<SimulationAdvanceResponse, Error, SimulationAdvanceCount>({
    mutationFn: (count) => advanceSimulation(getRequiredSimulationId(routeSimulationId), count),
    onSuccess: (response) => {
      queryClient.setQueryData<SimulationCandlePageResponse>(
        activeCandlesQueryKey,
        (currentCandles) => mergeCandlePageWithDelta(currentCandles, response),
      )
      queryClient.setQueryData<SimulationTradingResponse>(
        activeTradingQueryKey,
        response.trading,
      )
    },
  })

  const olderCandlesMutation = useMutation<
    SimulationCandlePageResponse,
    Error,
    OlderCandlePageRequest
  >({
    mutationFn: ({ cursor, simulationId: targetSimulationId }) =>
      getSimulationCandles(targetSimulationId, cursor),
    onSuccess: (olderPage, request) => {
      queryClient.setQueryData<SimulationCandlePageResponse>(
        simulationCandlesQueryKey(request.simulationId),
        (currentPage) => mergeCandlePages(currentPage, olderPage),
      )
    },
    onSettled: (_olderPage, _error, request) => {
      requestedCandlePageKeysRef.current.delete(request.requestKey)
    },
  })

  const finishMutation = useMutation<SimulationFinishResponse, Error>({
    mutationFn: () => finishSimulation(getRequiredSimulationId(routeSimulationId)),
    onSuccess: (response) => {
      setIsFinishConfirmOpen(false)
      queryClient.setQueryData<SimulationResponse | undefined>(
        activeSimulationQueryKey,
        (currentSimulation) =>
          currentSimulation === undefined
            ? currentSimulation
            : { ...currentSimulation, status: response.status },
      )
      queryClient.setQueryData<SimulationTradingResponse | undefined>(
        activeTradingQueryKey,
        (currentTradingState) =>
          currentTradingState === undefined
            ? currentTradingState
            : {
                ...currentTradingState,
                account: {
                  availableBalance: response.finalAsset,
                  lockedBalance: 0,
                },
                position: null,
              },
      )
    },
    onError: () => {
      setIsFinishConfirmOpen(false)
    },
  })

  const orderMutation = useMutation<MarketOrderResponse, Error>({
    mutationFn: () =>
      createMarketOrder(getRequiredSimulationId(routeSimulationId), {
        leverage,
        margin: Number(margin),
        side: orderSide,
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: activeTradingQueryKey })
    },
  })

  const closeAllMutation = useMutation<MarketOrderResponse, Error>({
    mutationFn: () => closeAllMarketPosition(getRequiredSimulationId(routeSimulationId)),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: activeTradingQueryKey })
    },
  })

  const shouldLoadAiReport =
    routeSimulationId !== null &&
    (isHistorySimulation || finishMutation.data?.status === 'CLOSED')
  const aiReportQuery = useQuery({
    enabled: shouldLoadAiReport,
    queryFn: () => getAiReport(getRequiredSimulationId(routeSimulationId)),
    queryKey:
      routeSimulationId === null
        ? ['simulation', 'invalid-ai-report']
        : aiReportQueryKey(routeSimulationId),
    refetchInterval: (query) => {
      const report = query.state.data
      const error = query.state.error
      return report?.status === 'PENDING' || (error instanceof ApiError && error.status === 404)
        ? aiReportRefetchIntervalMs
        : false
    },
    retry: false,
  })

  const historyTradingState =
    isHistorySimulation && simulationDetailQuery.data !== undefined
      ? toTradingResponseFromDetail(simulationDetailQuery.data)
      : undefined
  const historyFinishResult =
    isHistorySimulation && simulationDetailQuery.data !== undefined
      ? toFinishResponseFromDetail(simulationDetailQuery.data)
      : null
  const finishResult = finishMutation.data ?? historyFinishResult
  const isSimulationClosed = finishResult?.status === 'CLOSED'
  const visibleDockTabs = isSimulationClosed ? resultTradingDockTabs : tradingDockTabs
  const visibleDockTab = getVisibleDockTab(activeDockTab, visibleDockTabs)
  const candlesData = isHistorySimulation ? historyCandlesQuery.data : activeCandlesQuery.data
  const isCandlesLoading =
    simulationDetailQuery.isLoading ||
    (isHistorySimulation ? historyCandlesQuery.isLoading : activeCandlesQuery.isLoading)
  const isCandlesError =
    simulationDetailQuery.isError ||
    (isHistorySimulation ? historyCandlesQuery.isError : activeCandlesQuery.isError)
  const candlesError =
    simulationDetailQuery.error ??
    (isHistorySimulation ? historyCandlesQuery.error : activeCandlesQuery.error)
  const candlesByTimeframe = candlesData?.candlesByTimeframe ?? null
  const candles = candlesByTimeframe?.[selectedTimeframe] ?? []
  const hasAnyCandles =
    candlesByTimeframe !== null &&
    Object.values(candlesByTimeframe).some((timeframeCandles) => timeframeCandles.length > 0)
  const advanceErrorMessage = getNullableErrorMessage(advanceMutation.error)
  const orderErrorMessage = getNullableErrorMessage(orderMutation.error)
  const closeAllErrorMessage = getNullableErrorMessage(closeAllMutation.error)
  const finishErrorMessage = getNullableErrorMessage(finishMutation.error)
  const olderCandlesErrorMessage = getNullableErrorMessage(olderCandlesMutation.error)
  const tradingState = isHistorySimulation ? historyTradingState : activeTradingQuery.data
  const isTradingLoading =
    simulationDetailQuery.isLoading ||
    (!isHistorySimulation && activeTradingQuery.isLoading)
  const isTradingError =
    simulationDetailQuery.isError ||
    (!isHistorySimulation && activeTradingQuery.isError)
  const isTradingFetching = !isHistorySimulation && activeTradingQuery.isFetching
  const tradingError = simulationDetailQuery.error ?? activeTradingQuery.error
  const accountAvailableBalance =
    finishResult?.finalAsset ?? tradingState?.account.availableBalance ?? null
  const accountLockedBalance =
    finishResult !== null ? 0 : (tradingState?.account.lockedBalance ?? null)
  const hasAccountSummary = accountAvailableBalance !== null && accountLockedBalance !== null
  const isAdvanceDisabled =
    isSimulationClosed ||
    isCandlesLoading ||
    isCandlesError ||
    advanceMutation.isPending ||
    olderCandlesMutation.isPending
  const currentTimeframe = selectedTimeframe
  const currentPosition = tradingState?.position ?? null
  const tradingOrders = tradingState?.orders ?? emptyTradingOrders
  const positionHistory = tradingState?.positionHistory ?? emptyPositionHistory
  const tradeEvaluations =
    aiReportQuery.data?.status === 'COMPLETED'
      ? aiReportQuery.data.tradeEvaluations
      : emptyTradeEvaluations
  const marginValue = Number(margin)
  const availableBalanceValue = toNullableNumber(tradingState?.account.availableBalance ?? null)
  const marginSliderMax = getMarginSliderMax(availableBalanceValue)
  const marginSliderValue = Number.isFinite(marginValue)
    ? clampNumber(marginValue, marginSliderMin, marginSliderMax)
    : marginSliderMin
  const marginPercentValue = getMarginPercent(marginSliderValue, marginSliderMax)
  const marginPercentInputValue = formatMarginPercentInput(marginPercentValue)
  const selectedLeverageIndex = Math.max(
    0,
    leverageOptions.findIndex((option) => option === leverage),
  )
  const isOrderDisabled =
    isSimulationClosed ||
    orderMutation.isPending ||
    isTradingLoading ||
    isTradingError ||
    !Number.isFinite(marginValue) ||
    marginValue <= 0
  const isCloseAllDisabled =
    isSimulationClosed ||
    currentPosition === null ||
    closeAllMutation.isPending ||
    orderMutation.isPending ||
    isTradingFetching ||
    isTradingError
  const isFinishDisabled =
    isSimulationClosed ||
    finishMutation.isPending ||
    simulationDetailQuery.isLoading ||
    simulationDetailQuery.isError

  function handleAdvance() {
    if (isAdvanceDisabled) {
      return
    }

    advanceMutation.reset()
    advanceMutation.mutate(selectedAdvanceCount)
  }

  function handleLoadOlderCandles() {
    if (
      routeSimulationId === null ||
      isHistorySimulation ||
      advanceMutation.isPending ||
      olderCandlesMutation.isPending ||
      activeCandlesQuery.data?.hasMore !== true ||
      activeCandlesQuery.data.nextCursor === null
    ) {
      return
    }

    const cursor = activeCandlesQuery.data.nextCursor
    const requestKey = `${routeSimulationId}:${cursor}`
    if (requestedCandlePageKeysRef.current.has(requestKey)) {
      return
    }

    requestedCandlePageKeysRef.current.add(requestKey)
    olderCandlesMutation.reset()
    olderCandlesMutation.mutate({ cursor, requestKey, simulationId: routeSimulationId })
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

  function handleMarginPercentChange(value: string) {
    if (value.trim() === '') {
      setMargin('')
      return
    }

    const percent = Number(value)
    if (!Number.isFinite(percent)) {
      return
    }

    const nextMargin = (clampNumber(percent, 0, 100) / 100) * marginSliderMax
    setMargin(formatMarginInput(nextMargin))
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
          <h1>그때살걸</h1>
        </Link>
        <UserMenu />
      </header>

      <section className="trading-layout futures-layout">
        <section
          className={`market-panel terminal-panel${isSimulationClosed ? ' market-panel-result' : ''}`}
        >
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

          {isCandlesLoading ? <p className="status-message">캔들 조회 중</p> : null}

          {finishErrorMessage !== null ? (
            <p className="error-message" role="alert">
              {finishErrorMessage}
            </p>
          ) : null}

          {isCandlesError ? (
            <div className="feedback-panel" role="alert">
              <strong>캔들 데이터를 불러오지 못했습니다.</strong>
              <p>{getErrorMessage(candlesError)}</p>
              <button
                className="secondary-action"
                onClick={() =>
                  void (isHistorySimulation
                    ? historyCandlesQuery.refetch()
                    : activeCandlesQuery.refetch())
                }
                type="button"
              >
                다시 시도
              </button>
            </div>
          ) : null}

          {!isCandlesLoading && !isCandlesError && !hasAnyCandles ? (
            <div className="empty-state">
              <strong>표시할 캔들이 없습니다.</strong>
              <p>시뮬레이션 캔들 데이터를 찾지 못했습니다.</p>
            </div>
          ) : null}

          {hasAnyCandles ? (
            <div className="market-workspace">
              <section className="chart-workbench">
                <div className="chart-toolbar">
                  <div className="chart-toolbar-left">
                    <div className="timeframe-control" role="group" aria-label="Timeframe">
                      {timeframeOptions.map((option) => (
                        <button
                          aria-pressed={selectedTimeframe === option}
                          key={option}
                          onClick={() => setSelectedTimeframe(option)}
                          type="button"
                        >
                          {option}
                        </button>
                      ))}
                    </div>

                    <div className="chart-view-toggle">
                      <button
                        aria-label={chartMode === 'candle' ? 'Line chart로 전환' : 'Candle chart로 전환'}
                        aria-pressed="true"
                        onClick={() => setChartMode((mode) => (mode === 'candle' ? 'line' : 'candle'))}
                        title={chartMode === 'candle' ? 'Line chart로 전환' : 'Candle chart로 전환'}
                        type="button"
                      >
                        {chartMode === 'candle' ? (
                          <span className="chart-type-icon chart-type-icon-candle" aria-hidden="true">
                            <span />
                            <span />
                            <span />
                          </span>
                        ) : (
                          <svg
                            className="chart-type-icon chart-type-icon-line"
                            aria-hidden="true"
                            viewBox="0 0 20 20"
                          >
                            <path d="M3 14L7.5 9.5L11 12L17 5" />
                            <circle cx="3" cy="14" r="1.4" />
                            <circle cx="7.5" cy="9.5" r="1.4" />
                            <circle cx="11" cy="12" r="1.4" />
                            <circle cx="17" cy="5" r="1.4" />
                          </svg>
                        )}
                        <span className="sr-only">{chartMode === 'candle' ? 'Candle' : 'Line'}</span>
                      </button>
                    </div>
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

                {olderCandlesErrorMessage !== null ? (
                  <p className="error-message" role="alert">
                    {olderCandlesErrorMessage}
                  </p>
                ) : null}

                {candles.length > 0 ? (
                  <Suspense
                    fallback={
                      <div
                        aria-label="차트 로딩 중"
                        className="candle-chart trading-view-chart chart-loading"
                      />
                    }
                  >
                    <TradingChart
                      candles={candles}
                      mode={chartMode}
                      orders={tradingOrders}
                      position={currentPosition}
                      positionHistory={positionHistory}
                      revealedStartTime={isSimulationClosed ? (finishResult?.startTime ?? null) : null}
                      tradeEvaluations={tradeEvaluations}
                      onLoadOlder={isHistorySimulation ? undefined : handleLoadOlderCandles}
                    />
                  </Suspense>
                ) : (
                  <div className="candle-chart trading-view-chart chart-empty-state">
                    <strong>{selectedTimeframe} 캔들이 아직 없습니다.</strong>
                    <p>현재 공개된 1분봉 시간 범위 안에 완성된 캔들이 없습니다.</p>
                  </div>
                )}
                <TradingDock
                  activeTab={visibleDockTab}
                  closeAllErrorMessage={closeAllErrorMessage}
                  isCloseAllDisabled={isCloseAllDisabled}
                  isCloseAllPending={closeAllMutation.isPending}
                  isSimulationClosed={isSimulationClosed}
                  onCloseAll={handleCloseAll}
                  onTabChange={setActiveDockTab}
                  orders={tradingOrders}
                  position={currentPosition}
                  positionHistory={positionHistory}
                  tabs={visibleDockTabs}
                />
                {finishResult !== null ? (
                  <SimulationResultPanel positionHistory={positionHistory} result={finishResult} />
                ) : null}
              </section>
            </div>
          ) : null}
        </section>

        {!isSimulationClosed ? (
          <aside className="detail-panel trading-side-panel terminal-panel order-terminal-panel">
            <section className="side-section">
              {isTradingLoading ? <p className="status-message">거래 상태 조회 중</p> : null}

              {isTradingError ? (
                <div className="feedback-panel compact-feedback" role="alert">
                  <strong>거래 상태를 불러오지 못했습니다.</strong>
                  <p>{getErrorMessage(tradingError)}</p>
                </div>
              ) : null}

              {hasAccountSummary ? (
                <dl className="compact-list">
                  <div>
                    <dt>Available</dt>
                    <dd>{formatUsd(accountAvailableBalance)}</dd>
                  </div>
                  <div>
                    <dt>Locked</dt>
                    <dd>{formatUsd(accountLockedBalance)}</dd>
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
                <span className="field-row">
                  <span>Margin (%)</span>
                  <strong>{formatUsd(marginValue)}</strong>
                </span>
                <span className="percent-input-wrap">
                  <input
                    inputMode="decimal"
                    max="100"
                    min="0"
                    onChange={(event) => handleMarginPercentChange(event.target.value)}
                    placeholder="1"
                    step="0.01"
                    type="number"
                    value={marginPercentInputValue}
                  />
                  <span aria-hidden="true">%</span>
                </span>
                <div
                  className="slider-control"
                  style={getRangeStyle(marginSliderValue, marginSliderMin, marginSliderMax)}
                >
                  <span className="slider-track" aria-hidden="true">
                    <span className="slider-fill" />
                    <span className="slider-thumb" />
                  </span>
                  <input
                    aria-label="Margin slider"
                    aria-valuetext={`${marginPercentInputValue}%`}
                    className="range-control"
                    max={marginSliderMax}
                    min={marginSliderMin}
                    onChange={(event) => setMargin(event.target.value)}
                    step="any"
                    type="range"
                    value={marginSliderValue}
                  />
                </div>
                <span className="range-meta">
                  <span>0%</span>
                  <span>100%</span>
                </span>
              </label>

              <label className="field-label range-field">
                <span className="field-row">
                  <span>Leverage</span>
                  <strong>{leverage}x</strong>
                </span>
                <div
                  className="slider-control"
                  style={getRangeStyle(selectedLeverageIndex, 0, leverageOptions.length - 1)}
                >
                  <span className="slider-track" aria-hidden="true">
                    <span className="slider-fill" />
                    <span className="slider-thumb" />
                  </span>
                  <input
                    aria-label="Leverage slider"
                    aria-valuetext={`${leverage}x`}
                    className="range-control"
                    max={leverageOptions.length - 1}
                    min="0"
                    onChange={(event) => setLeverage(leverageOptions[Number(event.target.value)])}
                    step="1"
                    type="range"
                    value={selectedLeverageIndex}
                  />
                </div>
                <span className="leverage-scale">
                  {leverageOptions.map((option) => (
                    <span data-selected={option === leverage} key={option}>
                      {option}x
                    </span>
                  ))}
                </span>
              </label>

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
        ) : null}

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

interface SimulationResultPanelProps {
  positionHistory: SimulationPositionHistoryResponse[]
  result: SimulationFinishResponse
}

function SimulationResultPanel({ positionHistory, result }: SimulationResultPanelProps) {
  return (
    <section className="simulation-result-panel">
      <div className="simulation-result-header">
        <div>
          <span className="label">Simulation Result</span>
          <h3>{result.assetSymbol} Closed</h3>
        </div>
        <strong data-tone={getToneFromNumber(result.profitRate)}>
          {formatPercent(toNullableNumber(result.profitRate))}
        </strong>
      </div>

      <dl className="simulation-result-grid">
        <div>
          <dt>Initial Asset</dt>
          <dd>{formatUsd(result.initialAsset)}</dd>
        </div>
        <div>
          <dt>Final Asset</dt>
          <dd>{formatUsd(result.finalAsset)}</dd>
        </div>
        <div data-tone={getToneFromNumber(result.profitRate)}>
          <dt>Profit Rate</dt>
          <dd>{formatPercent(toNullableNumber(result.profitRate))}</dd>
        </div>
        <div>
          <dt>Market Range</dt>
          <dd>
            {formatDateTime(result.startTime)}
            <br />
            {formatDateTime(result.endTime)}
          </dd>
        </div>
        <div>
          <dt>Closed At</dt>
          <dd>{formatDateTime(result.closedAt)}</dd>
        </div>
      </dl>

      <AiReportPanel
        initialRequestStatus={result.aiReportRequestStatus}
        positionHistory={positionHistory}
        simulationId={result.simulationId}
      />
    </section>
  )
}

interface TradingDockProps {
  activeTab: TradingDockTab
  closeAllErrorMessage: string | null
  isCloseAllDisabled: boolean
  isCloseAllPending: boolean
  isSimulationClosed: boolean
  onCloseAll: () => void
  onTabChange: (tab: TradingDockTab) => void
  orders: SimulationTradingOrderResponse[]
  position: SimulationTradingPositionResponse | null
  positionHistory: SimulationPositionHistoryResponse[]
  tabs: TradingDockTabItem[]
}

function TradingDock({
  activeTab,
  closeAllErrorMessage,
  isCloseAllDisabled,
  isCloseAllPending,
  isSimulationClosed,
  onCloseAll,
  onTabChange,
  orders,
  position,
  positionHistory,
  tabs,
}: TradingDockProps) {
  const openOrders = orders.filter(isPendingOrder)
  const orderHistory = orders
  const tradeHistory = orders.filter(isExecutedOrder)
  const tabCounts: Record<TradingDockTab, number> = {
    'open-orders': openOrders.length,
    'order-history': orderHistory.length,
    'position-history': positionHistory.length,
    positions: position === null ? 0 : 1,
    'trade-history': tradeHistory.length,
  }

  return (
    <section className="trading-dock terminal-panel">
      <div className="dock-tabs" role="tablist" aria-label="Trading state">
        {tabs.map((tab) => (
          <button
            aria-selected={activeTab === tab.id}
            key={tab.id}
            onClick={() => onTabChange(tab.id)}
            role="tab"
            type="button"
          >
            {tab.label}({tabCounts[tab.id]})
          </button>
        ))}
      </div>

      <div className="dock-table-wrap">
        {activeTab === 'positions' ? (
          <PositionsTable
            isCloseAllDisabled={isCloseAllDisabled}
            isCloseAllPending={isCloseAllPending}
            isSimulationClosed={isSimulationClosed}
            onCloseAll={onCloseAll}
            position={position}
          />
        ) : null}
        {activeTab === 'open-orders' ? <OrdersTable emptyMessage="대기 중인 주문이 없습니다." orders={openOrders} /> : null}
        {activeTab === 'order-history' ? <OrdersTable emptyMessage="주문 기록이 없습니다." orders={orderHistory} /> : null}
        {activeTab === 'trade-history' ? <OrdersTable emptyMessage="체결 기록이 없습니다." orders={tradeHistory} /> : null}
        {activeTab === 'position-history' ? <PositionHistoryTable positions={positionHistory} /> : null}
      </div>
      {closeAllErrorMessage !== null ? (
        <p className="error-message dock-error" role="alert">
          {closeAllErrorMessage}
        </p>
      ) : null}
    </section>
  )
}

interface PositionsTableProps {
  isCloseAllDisabled: boolean
  isCloseAllPending: boolean
  isSimulationClosed: boolean
  onCloseAll: () => void
  position: SimulationTradingPositionResponse | null
}

function PositionsTable({
  isCloseAllDisabled,
  isCloseAllPending,
  isSimulationClosed,
  onCloseAll,
  position,
}: PositionsTableProps) {
  return (
    <table className="data-table dock-table dock-position-table">
      <thead>
        <tr>
          <th>Symbol</th>
          <th>Size</th>
          <th>Entry Price</th>
          <th>Liq.Price</th>
          <th>Margin</th>
          <th>PNL(ROI %)</th>
          <th>Status</th>
          <th>Action</th>
        </tr>
      </thead>
      <tbody>
        {position === null ? null : (
          <tr>
            <td>
              <span className="dock-symbol">BTCUSDT</span>
              <span className="dock-badge">{position.side}</span>
              <span className="dock-badge">{position.leverage}x</span>
            </td>
            <td data-tone={position.side === 'LONG' ? 'positive' : 'negative'}>
              {formatNumber(position.quantity, 8)} BTC
            </td>
            <td>{formatPrice(position.entryPrice)}</td>
            <td>{formatPrice(position.liquidationPrice)}</td>
            <td>{formatUsd(position.margin)}</td>
            <td data-tone={getToneFromNumber(position.unrealizedPnl)}>
              {formatUsd(position.unrealizedPnl)}
              <br />
              {formatPercent(toNullableNumber(position.profitRate))}
            </td>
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
            <td colSpan={8}>현재 보유 중인 포지션이 없습니다.</td>
          </tr>
        ) : null}
      </tbody>
    </table>
  )
}

interface OrdersTableProps {
  emptyMessage: string
  orders: SimulationTradingOrderResponse[]
}

function OrdersTable({ emptyMessage, orders }: OrdersTableProps) {
  return (
    <table className="data-table dock-table dock-orders-table">
      <thead>
        <tr>
          <th>Symbol</th>
          <th>Side</th>
          <th>Type</th>
          <th>Margin</th>
          <th>Qty</th>
          <th>Price</th>
          <th>Leverage</th>
          <th>Status</th>
          <th>Time</th>
        </tr>
      </thead>
      <tbody>
        {orders.map((order) => (
          <tr key={order.orderId}>
            <td>
              <span className="dock-symbol">BTCUSDT</span>
            </td>
            <td data-tone={order.side === 'BUY' ? 'positive' : 'negative'}>{order.side}</td>
            <td>{order.orderType}</td>
            <td>{formatUsd(order.margin)}</td>
            <td>{formatNumber(order.quantity, 8)} BTC</td>
            <td>{formatPrice(order.executedPrice)}</td>
            <td>{order.leverage}x</td>
            <td>{order.status}</td>
            <td>{formatDateTime(order.executedAt)}</td>
          </tr>
        ))}
        {orders.length === 0 ? (
          <tr>
            <td colSpan={9}>{emptyMessage}</td>
          </tr>
        ) : null}
      </tbody>
    </table>
  )
}

interface PositionHistoryTableProps {
  positions: SimulationPositionHistoryResponse[]
}

function PositionHistoryTable({ positions }: PositionHistoryTableProps) {
  return (
    <table className="data-table dock-table dock-position-table">
      <thead>
        <tr>
          <th>Symbol</th>
          <th>Side</th>
          <th>Size</th>
          <th>Entry Price</th>
          <th>Exit Price</th>
          <th>PNL(ROI %)</th>
          <th>Status</th>
          <th>Closed At</th>
        </tr>
      </thead>
      <tbody>
        {positions.map((position) => (
          <tr key={position.positionId}>
            <td>
              <span className="dock-symbol">BTCUSDT</span>
            </td>
            <td data-tone={position.side === 'LONG' ? 'positive' : 'negative'}>{position.side}</td>
            <td>{formatNumber(position.quantity, 8)} BTC</td>
            <td>{formatPrice(position.entryPrice)}</td>
            <td>{formatPrice(position.exitPrice)}</td>
            <td data-tone={getToneFromNumber(position.realizedPnl)}>
              {formatUsd(position.realizedPnl)}
              <br />
              {formatPercent(toNullableNumber(position.profitRate))}
            </td>
            <td>{position.status}</td>
            <td>{formatDateTime(position.closedAt)}</td>
          </tr>
        ))}
        {positions.length === 0 ? (
          <tr>
            <td colSpan={8}>포지션 기록이 없습니다.</td>
          </tr>
        ) : null}
      </tbody>
    </table>
  )
}

function isPendingOrder(order: SimulationTradingOrderResponse): boolean {
  return order.status.toUpperCase() === 'PENDING'
}

function isExecutedOrder(order: SimulationTradingOrderResponse): boolean {
  const status = order.status.toUpperCase()
  return status === 'EXECUTED' || status === 'FILLED'
}

function getVisibleDockTab(activeTab: TradingDockTab, tabs: TradingDockTabItem[]): TradingDockTab {
  return tabs.find((tab) => tab.id === activeTab)?.id ?? 'order-history'
}

function parseSimulationId(value: string | undefined): number | null {
  if (value === undefined) {
    return null
  }

  const parsedValue = Number(value)
  return Number.isInteger(parsedValue) && parsedValue > 0 ? parsedValue : null
}

function getRequiredSimulationId(simulationId: number | null): number {
  if (simulationId === null) {
    throw new Error('유효하지 않은 시뮬레이션입니다.')
  }

  return simulationId
}

function toTradingResponseFromDetail(detail: SimulationDetailResponse): SimulationTradingResponse {
  return {
    account: {
      availableBalance: detail.simulation.finalAsset ?? detail.simulation.initialAsset,
      lockedBalance: 0,
    },
    orders: detail.orders.map((order) => ({
      executedAt: order.executedAt,
      executedPrice: order.executedPrice,
      executedSequence: null,
      leverage: order.leverage,
      margin: order.margin,
      orderId: order.orderId,
      orderType: order.orderType,
      quantity: order.quantity,
      side: order.side,
      status: order.status,
    })),
    position: null,
    positionHistory: detail.positions,
  }
}

function toFinishResponseFromDetail(detail: SimulationDetailResponse): SimulationFinishResponse | null {
  const { simulation } = detail

  if (
    simulation.status !== 'CLOSED' ||
    simulation.closedAt == null ||
    simulation.endTime == null ||
    simulation.finalAsset == null ||
    simulation.profitRate == null ||
    simulation.startTime == null
  ) {
    return null
  }

  return {
    assetSymbol: simulation.assetSymbol,
    closedAt: simulation.closedAt,
    endTime: simulation.endTime,
    finalAsset: simulation.finalAsset,
    initialAsset: simulation.initialAsset,
    profitRate: simulation.profitRate,
    simulationId: simulation.simulationId,
    startTime: simulation.startTime,
    status: simulation.status,
  }
}

function mergeCandlePageWithDelta(
  currentPage: SimulationCandlePageResponse | undefined,
  delta: SimulationCandlesResponse,
): SimulationCandlePageResponse | undefined {
  if (currentPage === undefined) {
    return undefined
  }

  return {
    ...currentPage,
    candlesByTimeframe: mergeCandlesByTimeframe(currentPage, delta).candlesByTimeframe,
  }
}

function mergeCandlePages(
  currentPage: SimulationCandlePageResponse | undefined,
  olderPage: SimulationCandlePageResponse,
): SimulationCandlePageResponse {
  if (currentPage === undefined) {
    return olderPage
  }

  return {
    candlesByTimeframe: mergeCandlesByTimeframe(currentPage, olderPage).candlesByTimeframe,
    hasMore: olderPage.hasMore,
    nextCursor: olderPage.nextCursor,
  }
}

function mergeCandlesByTimeframe(
  currentCandles: SimulationCandlesResponse | undefined,
  nextCandles: SimulationCandlesResponse,
): SimulationCandlesResponse {
  if (currentCandles === undefined) {
    return nextCandles
  }

  return {
    candlesByTimeframe: Object.fromEntries(
      simulationTimeframes.map((timeframe) => [
        timeframe,
        mergeCandleSeries(
          currentCandles.candlesByTimeframe[timeframe] ?? [],
          nextCandles.candlesByTimeframe[timeframe] ?? [],
        ),
      ]),
    ) as Record<SimulationTimeframe, SimulationCandleResponse[]>,
  }
}

function mergeCandleSeries(
  currentCandles: SimulationCandleResponse[],
  nextCandles: SimulationCandleResponse[],
): SimulationCandleResponse[] {
  if (currentCandles.length === 0) {
    return nextCandles
  }

  if (nextCandles.length === 0) {
    return currentCandles
  }

  const candlesByPosition = new Map<string, SimulationCandleResponse>()

  for (const candle of currentCandles) {
    candlesByPosition.set(getCandlePositionKey(candle), candle)
  }

  for (const candle of nextCandles) {
    candlesByPosition.set(getCandlePositionKey(candle), candle)
  }

  return Array.from(candlesByPosition.values()).sort(
    (first, second) => first.startSequence - second.startSequence,
  )
}

function getCandlePositionKey(candle: SimulationCandleResponse): string {
  return `${candle.startSequence}:${candle.endSequence}`
}

function formatPrice(value: number | string | null): string {
  const numericValue = toNullableNumber(value)
  return numericValue === null ? '-' : priceFormatter.format(numericValue)
}

function getMarginSliderMax(availableBalance: number | null): number {
  if (availableBalance === null) {
    return fallbackMarginSliderMax
  }

  return Math.max(minimumMarginSliderMax, availableBalance)
}

function getRangeStyle(value: number, min: number, max: number): CSSProperties {
  if (max <= min) {
    return { '--range-progress': '0%' } as CSSProperties
  }

  const progress = ((value - min) / (max - min)) * 100
  return { '--range-progress': `${clampNumber(progress, 0, 100)}%` } as CSSProperties
}

function getMarginPercent(value: number, max: number): number {
  if (max <= 0) {
    return 0
  }

  return clampNumber((value / max) * 100, 0, 100)
}

function formatMarginPercentInput(value: number): string {
  if (!Number.isFinite(value)) {
    return ''
  }

  return trimTrailingZeros(value.toFixed(2))
}

function formatMarginInput(value: number): string {
  if (!Number.isFinite(value)) {
    return ''
  }

  return trimTrailingZeros(value.toFixed(8))
}

function trimTrailingZeros(value: string): string {
  return value.replace(/\.?0+$/, '')
}

function clampNumber(value: number, min: number, max: number): number {
  return Math.min(Math.max(value, min), max)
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
