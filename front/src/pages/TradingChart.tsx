import { useEffect, useMemo, useRef, useState } from 'react'
import {
  CandlestickSeries,
  ColorType,
  createChart,
  createSeriesMarkers,
  HistogramSeries,
  LineStyle,
  LineSeries,
  type CandlestickData,
  type HistogramData,
  type IChartApi,
  type IPriceLine,
  type ISeriesApi,
  type ISeriesMarkersPluginApi,
  type LineData,
  type LogicalRange,
  type MouseEventParams,
  type SeriesMarker,
  type Time,
} from 'lightweight-charts'
import type {
  SimulationCandleResponse,
  AiTradeEvaluationResponse,
  SimulationPositionHistoryResponse,
  SimulationTradingOrderResponse,
  SimulationTradingPositionResponse,
} from '../shared/api/simulationApi'

interface TradingChartProps {
  candles: SimulationCandleResponse[]
  mode: 'candle' | 'line'
  orders: SimulationTradingOrderResponse[]
  onLoadOlder?: () => void
  position: SimulationTradingPositionResponse | null
  positionHistory: SimulationPositionHistoryResponse[]
  revealedStartTime: string | null
  tradeEvaluations: AiTradeEvaluationResponse[]
}

interface ChartTradeEvaluation {
  assessment: string
  markerLabel: '진입' | '종료'
  oneLineAssessment: string
  positionId: number
  side: 'LONG' | 'SHORT'
  tradeNumber: number
}

interface TradingChartData {
  candleData: CandlestickData<Time>[]
  lineData: LineData<Time>[]
  volumeData: HistogramData<Time>[]
}

interface ChartSeriesDataPoint {
  candle: CandlestickData<Time>
  line: LineData<Time>
  volume: HistogramData<Time>
}

interface TimeAxisContext {
  candles: SimulationCandleResponse[]
  revealedStartTime: string | null
}

type ChartDataApplyResult =
  | { mode: 'append'; prependedCount: 0 }
  | { mode: 'prepend'; prependedCount: number }
  | { mode: 'reset'; prependedCount: 0 }

const appendAnimationTargetDurationMs = 700
const appendAnimationMinDelayMs = 8
const appendAnimationMaxDelayMs = 28
const initialVisibleCandleCount = 100
const leftLoadThreshold = 10
const millisecondsPerMinute = 60_000
const chartRightOffset = 8

const chartColors = {
  background: '#0b0e11',
  down: '#f6465d',
  grid: '#2b3139',
  muted: '#929aa5',
  text: '#eaecef',
  up: '#0ecb81',
}

export function TradingChart({
  candles,
  mode,
  onLoadOlder,
  orders,
  position,
  positionHistory,
  revealedStartTime,
  tradeEvaluations,
}: TradingChartProps) {
  const containerRef = useRef<HTMLDivElement | null>(null)
  const chartRef = useRef<IChartApi | null>(null)
  const candleSeriesRef = useRef<ISeriesApi<'Candlestick'> | null>(null)
  const lineSeriesRef = useRef<ISeriesApi<'Line'> | null>(null)
  const volumeSeriesRef = useRef<ISeriesApi<'Histogram'> | null>(null)
  const candleMarkersRef = useRef<ISeriesMarkersPluginApi<Time> | null>(null)
  const lineMarkersRef = useRef<ISeriesMarkersPluginApi<Time> | null>(null)
  const tooltipRef = useRef<HTMLDivElement | null>(null)
  const activeTooltipTimeRef = useRef<number | null>(null)
  const onLoadOlderRef = useRef(onLoadOlder)
  const hasNavigationIntentRef = useRef(false)
  const chartStateRef = useRef<{
    positionPriceLines: {
      candle: IPriceLine | null
      line: IPriceLine | null
    }
    previousCandles: SimulationCandleResponse[] | null
    renderedCandleCount: number
    appendAnimationTimerId: number | null
  }>({
    appendAnimationTimerId: null,
    positionPriceLines: { candle: null, line: null },
    previousCandles: null,
    renderedCandleCount: 0,
  })
  const timeAxisContextRef = useRef<TimeAxisContext>({ candles, revealedStartTime })
  const usesDateTimeAxis = toWallClockTimestampMs(revealedStartTime) !== null
  const markerData = useMemo(() => getTradeMarkers(candles, orders), [candles, orders])
  const tradeEvaluationsByTime = useMemo(
    () => getTradeEvaluationsByTime(candles, positionHistory, tradeEvaluations),
    [candles, positionHistory, tradeEvaluations],
  )
  const tradeEvaluationsByTimeRef = useRef(tradeEvaluationsByTime)
  const [hoveredTradeEvaluations, setHoveredTradeEvaluations] = useState<ChartTradeEvaluation[]>([])

  useEffect(() => {
    tradeEvaluationsByTimeRef.current = tradeEvaluationsByTime
    hideTradeEvaluationTooltip(tooltipRef.current, activeTooltipTimeRef, setHoveredTradeEvaluations)
  }, [tradeEvaluationsByTime])

  useEffect(() => {
    timeAxisContextRef.current = { candles, revealedStartTime }
  }, [candles, revealedStartTime])

  useEffect(() => {
    onLoadOlderRef.current = onLoadOlder
  }, [onLoadOlder])

  useEffect(() => {
    if (containerRef.current === null) {
      return
    }

    const container = containerRef.current
    const chart = createChart(container, {
      autoSize: true,
      crosshair: {
        horzLine: {
          color: 'rgba(234, 236, 239, 0.36)',
          labelBackgroundColor: chartColors.background,
        },
        mode: 0,
        vertLine: {
          color: 'rgba(234, 236, 239, 0.22)',
          labelBackgroundColor: chartColors.background,
          labelVisible: usesDateTimeAxis,
        },
      },
      grid: {
        horzLines: {
          color: 'rgba(43, 49, 57, 0.82)',
        },
        vertLines: {
          color: 'rgba(43, 49, 57, 0.82)',
        },
      },
      handleScale: {
        axisDoubleClickReset: true,
        axisPressedMouseMove: true,
        mouseWheel: true,
        pinch: true,
      },
      handleScroll: {
        horzTouchDrag: true,
        mouseWheel: true,
        pressedMouseMove: true,
        vertTouchDrag: true,
      },
      layout: {
        attributionLogo: false,
        background: {
          color: chartColors.background,
          type: ColorType.Solid,
        },
        fontFamily:
          'Inter, ui-sans-serif, system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif',
        fontSize: 12,
        textColor: chartColors.muted,
      },
      localization: {
        timeFormatter: (time: Time) =>
          usesDateTimeAxis
            ? formatChartCrosshairDateTime(time, timeAxisContextRef.current)
            : String(time),
      },
      leftPriceScale: {
        visible: false,
      },
      rightPriceScale: {
        borderColor: chartColors.grid,
        borderVisible: true,
        scaleMargins: {
          bottom: 0.24,
          top: 0.08,
        },
        visible: true,
      },
      timeScale: {
        borderColor: chartColors.grid,
        borderVisible: true,
        fixLeftEdge: false,
        fixRightEdge: false,
        rightOffset: chartRightOffset,
        secondsVisible: false,
        tickMarkFormatter: (time: Time) =>
          usesDateTimeAxis
            ? formatChartTickDateTime(time, timeAxisContextRef.current)
            : String(time),
        timeVisible: false,
      },
    })

    const candleSeries = chart.addSeries(CandlestickSeries, {
      borderDownColor: chartColors.down,
      borderUpColor: chartColors.up,
      downColor: chartColors.down,
      priceLineColor: chartColors.up,
      priceLineVisible: true,
      priceScaleId: 'right',
      upColor: chartColors.up,
      wickDownColor: chartColors.down,
      wickUpColor: chartColors.up,
    })
    const lineSeries = chart.addSeries(LineSeries, {
      color: chartColors.up,
      lineWidth: 2,
      priceLineColor: chartColors.up,
      priceLineVisible: true,
      priceScaleId: 'right',
    })
    const volumeSeries = chart.addSeries(HistogramSeries, {
      lastValueVisible: false,
      priceFormat: {
        type: 'volume',
      },
      priceLineVisible: false,
      priceScaleId: '',
    })
    const markerOptions = {
      autoScale: true,
      zOrder: 'top' as const,
    }
    const candleMarkers = createSeriesMarkers(candleSeries, [], markerOptions)
    const lineMarkers = createSeriesMarkers(lineSeries, [], markerOptions)

    chart.priceScale('').applyOptions({
      scaleMargins: {
        bottom: 0,
        top: 0.78,
      },
    })

    chartRef.current = chart
    candleSeriesRef.current = candleSeries
    lineSeriesRef.current = lineSeries
    volumeSeriesRef.current = volumeSeries
    candleMarkersRef.current = candleMarkers
    lineMarkersRef.current = lineMarkers

    const markNavigationIntent = () => {
      hasNavigationIntentRef.current = true
    }
    const handleVisibleRangeChange = (range: LogicalRange | null) => {
      if (
        range === null ||
        range.from > leftLoadThreshold ||
        !hasNavigationIntentRef.current
      ) {
        return
      }

      hasNavigationIntentRef.current = false
      onLoadOlderRef.current?.()
    }
    const handleCrosshairMove = (event: MouseEventParams<Time>) => {
      updateTradeEvaluationTooltip(
        event,
        container,
        tooltipRef.current,
        tradeEvaluationsByTimeRef.current,
        activeTooltipTimeRef,
        setHoveredTradeEvaluations,
      )
    }
    container.addEventListener('pointerdown', markNavigationIntent)
    container.addEventListener('wheel', markNavigationIntent, { passive: true })
    chart.subscribeCrosshairMove(handleCrosshairMove)
    chart.timeScale().subscribeVisibleLogicalRangeChange(handleVisibleRangeChange)

    return () => {
      cancelAppendAnimation(chartStateRef.current)
      container.removeEventListener('pointerdown', markNavigationIntent)
      container.removeEventListener('wheel', markNavigationIntent)
      chart.unsubscribeCrosshairMove(handleCrosshairMove)
      chart.timeScale().unsubscribeVisibleLogicalRangeChange(handleVisibleRangeChange)
      chart.remove()
      chartRef.current = null
      candleSeriesRef.current = null
      lineSeriesRef.current = null
      volumeSeriesRef.current = null
      candleMarkersRef.current = null
      lineMarkersRef.current = null
      chartStateRef.current = {
        appendAnimationTimerId: null,
        positionPriceLines: { candle: null, line: null },
        previousCandles: null,
        renderedCandleCount: 0,
      }
    }
  }, [usesDateTimeAxis])

  useEffect(() => {
    const chart = chartRef.current
    const candleSeries = candleSeriesRef.current
    const lineSeries = lineSeriesRef.current
    const volumeSeries = volumeSeriesRef.current
    const candleMarkers = candleMarkersRef.current
    const lineMarkers = lineMarkersRef.current

    if (
      chart === null ||
      candleSeries === null ||
      lineSeries === null ||
      volumeSeries === null ||
      candleMarkers === null ||
      lineMarkers === null
    ) {
      return
    }

    const previousVisibleRange = chart.timeScale().getVisibleLogicalRange()
    const applyResult = applyChartData(
      candleSeries,
      lineSeries,
      volumeSeries,
      chartStateRef.current,
      candles,
    )

    candleMarkers.setMarkers(markerData)
    lineMarkers.setMarkers(markerData)
    candleSeries.applyOptions({ visible: mode === 'candle' })
    lineSeries.applyOptions({ visible: mode === 'line' })
    if (applyResult.mode === 'prepend' && previousVisibleRange !== null) {
      chart.timeScale().setVisibleLogicalRange({
        from: previousVisibleRange.from + applyResult.prependedCount,
        to: previousVisibleRange.to + applyResult.prependedCount,
      })
    } else if (applyResult.mode === 'reset') {
      setInitialVisibleRange(chart, candles.length)
    }
    chartStateRef.current.previousCandles = candles
  }, [candles, markerData, mode, usesDateTimeAxis])

  useEffect(() => {
    const candleSeries = candleSeriesRef.current
    const lineSeries = lineSeriesRef.current

    if (candleSeries === null || lineSeries === null) {
      return
    }

    removePositionPriceLines(candleSeries, lineSeries, chartStateRef.current.positionPriceLines)
    chartStateRef.current.positionPriceLines = { candle: null, line: null }

    if (position === null) {
      return
    }

    const price = toNullableNumber(position.entryPrice)
    if (price === null) {
      return
    }

    const color = position.side === 'LONG' ? chartColors.up : chartColors.down
    const priceLineOptions = {
      axisLabelColor: color,
      axisLabelTextColor: chartColors.background,
      axisLabelVisible: true,
      color,
      lineStyle: LineStyle.Dashed,
      lineWidth: 2 as const,
      price,
      title: `${position.side} Entry`,
    }

    chartStateRef.current.positionPriceLines = {
      candle: candleSeries.createPriceLine(priceLineOptions),
      line: lineSeries.createPriceLine(priceLineOptions),
    }
  }, [position])

  return (
    <div
      aria-label={mode === 'candle' ? '표시 중인 캔들 OHLC 흐름' : '표시 중인 캔들 종가 흐름'}
      className="candle-chart trading-view-chart"
      data-candle-count={candles.length}
    >
      <div className="trading-chart-canvas" ref={containerRef} />
      <div className="chart-trade-evaluation-tooltip" ref={tooltipRef} role="tooltip">
        {hoveredTradeEvaluations.map((evaluation) => (
          <article key={`${evaluation.positionId}-${evaluation.markerLabel}`}>
            <span>
              거래 {evaluation.tradeNumber} · {evaluation.side === 'LONG' ? '롱' : '숏'} ·{' '}
              {evaluation.markerLabel}
            </span>
            <strong>{evaluation.oneLineAssessment}</strong>
            <p>{evaluation.assessment}</p>
          </article>
        ))}
      </div>
    </div>
  )
}

function getTradeEvaluationsByTime(
  candles: SimulationCandleResponse[],
  positions: SimulationPositionHistoryResponse[],
  evaluations: AiTradeEvaluationResponse[],
): Map<number, ChartTradeEvaluation[]> {
  if (candles.length === 0 || positions.length === 0 || evaluations.length === 0) {
    return new Map()
  }

  const evaluationsByPositionId = new Map(
    evaluations.map((evaluation) => [evaluation.positionId, evaluation]),
  )
  const evaluationsByTime = new Map<number, ChartTradeEvaluation[]>()

  for (const position of positions) {
    const evaluation = evaluationsByPositionId.get(position.positionId)
    if (evaluation === undefined) {
      continue
    }

    const baseEvaluation = {
      assessment: evaluation.assessment,
      oneLineAssessment: evaluation.oneLineAssessment,
      positionId: position.positionId,
      side: position.side,
      tradeNumber: evaluation.tradeNumber,
    }
    addTradeEvaluationAtDateTime(
      evaluationsByTime,
      candles,
      position.openedAt,
      { ...baseEvaluation, markerLabel: '진입' },
    )
    if (position.closedAt !== null) {
      addTradeEvaluationAtDateTime(
        evaluationsByTime,
        candles,
        position.closedAt,
        { ...baseEvaluation, markerLabel: '종료' },
      )
    }
  }

  return evaluationsByTime
}

function addTradeEvaluationAtDateTime(
  evaluationsByTime: Map<number, ChartTradeEvaluation[]>,
  candles: SimulationCandleResponse[],
  dateTime: string,
  evaluation: ChartTradeEvaluation,
) {
  const candleTime = findCandleTimeByDateTime(candles, dateTime)
  if (candleTime === null) {
    return
  }

  const existing = evaluationsByTime.get(candleTime) ?? []
  const isDuplicate = existing.some(
    (item) => item.positionId === evaluation.positionId && item.markerLabel === evaluation.markerLabel,
  )
  if (!isDuplicate) {
    evaluationsByTime.set(candleTime, [...existing, evaluation])
  }
}

function findCandleTimeByDateTime(
  candles: SimulationCandleResponse[],
  targetDateTime: string,
): number | null {
  const targetTime = Date.parse(targetDateTime)
  if (!Number.isFinite(targetTime)) {
    return null
  }

  const candleIndex = candles.findIndex((candle) => {
    const openTime = candle.openTime === undefined ? Number.NaN : Date.parse(candle.openTime)
    const closeTime = candle.closeTime === undefined ? Number.NaN : Date.parse(candle.closeTime)
    return Number.isFinite(openTime) && Number.isFinite(closeTime) && openTime <= targetTime && targetTime <= closeTime
  })

  return candleIndex < 0 ? null : candleIndex + 1
}

function updateTradeEvaluationTooltip(
  event: MouseEventParams<Time>,
  container: HTMLDivElement,
  tooltip: HTMLDivElement | null,
  evaluationsByTime: Map<number, ChartTradeEvaluation[]>,
  activeTooltipTimeRef: { current: number | null },
  setHoveredTradeEvaluations: (evaluations: ChartTradeEvaluation[]) => void,
) {
  if (tooltip === null || event.time === undefined || event.point === undefined) {
    hideTradeEvaluationTooltip(tooltip, activeTooltipTimeRef, setHoveredTradeEvaluations)
    return
  }

  const time = Number(event.time)
  const evaluations = evaluationsByTime.get(time)
  if (evaluations === undefined) {
    hideTradeEvaluationTooltip(tooltip, activeTooltipTimeRef, setHoveredTradeEvaluations)
    return
  }

  if (activeTooltipTimeRef.current !== time) {
    activeTooltipTimeRef.current = time
    setHoveredTradeEvaluations(evaluations)
  }

  const tooltipWidth = Math.min(360, Math.max(120, container.clientWidth - 24))
  const tooltipMaxHeight = Math.min(220, Math.max(100, container.clientHeight - 24))
  const left = Math.min(
    Math.max(event.point.x + 16, 12),
    Math.max(12, container.clientWidth - tooltipWidth - 12),
  )
  const preferredTop =
    event.point.y > container.clientHeight / 2
      ? event.point.y - tooltipMaxHeight - 16
      : event.point.y + 16
  const top = Math.min(
    Math.max(preferredTop, 12),
    Math.max(12, container.clientHeight - tooltipMaxHeight - 12),
  )
  tooltip.style.width = `${tooltipWidth}px`
  tooltip.style.maxHeight = `${tooltipMaxHeight}px`
  tooltip.style.left = `${left}px`
  tooltip.style.top = `${top}px`
  tooltip.dataset.visible = 'true'
}

function hideTradeEvaluationTooltip(
  tooltip: HTMLDivElement | null,
  activeTooltipTimeRef: { current: number | null },
  setHoveredTradeEvaluations: (evaluations: ChartTradeEvaluation[]) => void,
) {
  if (tooltip !== null) {
    tooltip.dataset.visible = 'false'
  }
  if (activeTooltipTimeRef.current !== null) {
    activeTooltipTimeRef.current = null
    setHoveredTradeEvaluations([])
  }
}

function getTradingChartData(candles: SimulationCandleResponse[]): TradingChartData {
  const candleData: CandlestickData<Time>[] = []
  const lineData: LineData<Time>[] = []
  const volumeData: HistogramData<Time>[] = []

  for (let index = 0; index < candles.length; index += 1) {
    const chartPoint = toChartSeriesDataPoint(candles[index], index)
    candleData.push(chartPoint.candle)
    lineData.push(chartPoint.line)
    volumeData.push(chartPoint.volume)
  }

  return {
    candleData,
    lineData,
    volumeData,
  }
}

function toChartSeriesDataPoint(
  candle: SimulationCandleResponse,
  index: number,
): ChartSeriesDataPoint {
  const time = (index + 1) as Time
  const open = toNumber(candle.openPrice)
  const high = toNumber(candle.highPrice)
  const low = toNumber(candle.lowPrice)
  const close = toNumber(candle.closePrice)
  const isPositive = close >= open

  return {
    candle: {
      close,
      high,
      low,
      open,
      time,
    },
    line: {
      time,
      value: close,
    },
    volume: {
      color: isPositive ? 'rgba(14, 203, 129, 0.5)' : 'rgba(246, 70, 93, 0.5)',
      time,
      value: toNumber(candle.volume),
    },
  }
}

function applyChartData(
  candleSeries: ISeriesApi<'Candlestick'>,
  lineSeries: ISeriesApi<'Line'>,
  volumeSeries: ISeriesApi<'Histogram'>,
  chartState: {
    appendAnimationTimerId: number | null
    previousCandles: SimulationCandleResponse[] | null
    renderedCandleCount: number
  },
  nextCandles: SimulationCandleResponse[],
): ChartDataApplyResult {
  const previousCandles = chartState.previousCandles
  const prependedCount = getPrependedCandleCount(previousCandles, nextCandles)

  if (prependedCount > 0) {
    cancelAppendAnimation(chartState)
    const nextChartData = getTradingChartData(nextCandles)
    candleSeries.setData(nextChartData.candleData)
    lineSeries.setData(nextChartData.lineData)
    volumeSeries.setData(nextChartData.volumeData)
    chartState.renderedCandleCount = nextCandles.length
    return { mode: 'prepend', prependedCount }
  }

  if (!canAppendCandles(previousCandles, nextCandles)) {
    cancelAppendAnimation(chartState)
    const nextChartData = getTradingChartData(nextCandles)
    candleSeries.setData(nextChartData.candleData)
    lineSeries.setData(nextChartData.lineData)
    volumeSeries.setData(nextChartData.volumeData)
    chartState.renderedCandleCount = nextCandles.length
    return { mode: 'reset', prependedCount: 0 }
  }

  if (nextCandles.length <= chartState.renderedCandleCount) {
    return { mode: 'append', prependedCount: 0 }
  }

  animateAppendedCandles(
    candleSeries,
    lineSeries,
    volumeSeries,
    chartState,
    nextCandles,
    chartState.renderedCandleCount,
  )

  return { mode: 'append', prependedCount: 0 }
}

function setInitialVisibleRange(chart: IChartApi, candleCount: number) {
  if (candleCount <= initialVisibleCandleCount) {
    chart.timeScale().fitContent()
    return
  }

  chart.timeScale().setVisibleLogicalRange({
    from: candleCount - initialVisibleCandleCount,
    to: candleCount - 1 + chartRightOffset,
  })
}

function animateAppendedCandles(
  candleSeries: ISeriesApi<'Candlestick'>,
  lineSeries: ISeriesApi<'Line'>,
  volumeSeries: ISeriesApi<'Histogram'>,
  chartState: {
    appendAnimationTimerId: number | null
    renderedCandleCount: number
  },
  nextCandles: SimulationCandleResponse[],
  startIndex: number,
) {
  cancelAppendAnimation(chartState)

  const appendCount = nextCandles.length - startIndex
  if (appendCount <= 0) {
    return
  }

  const delayMs = getAppendAnimationDelayMs(appendCount)
  let nextIndex = startIndex

  const appendNextCandle = () => {
    const chartPoint = toChartSeriesDataPoint(nextCandles[nextIndex], nextIndex)
    candleSeries.update(chartPoint.candle)
    lineSeries.update(chartPoint.line)
    volumeSeries.update(chartPoint.volume)
    nextIndex += 1
    chartState.renderedCandleCount = nextIndex

    if (nextIndex >= nextCandles.length) {
      chartState.appendAnimationTimerId = null
      return
    }

    chartState.appendAnimationTimerId = window.setTimeout(appendNextCandle, delayMs)
  }

  appendNextCandle()
}

function cancelAppendAnimation(chartState: { appendAnimationTimerId: number | null }) {
  if (chartState.appendAnimationTimerId === null) {
    return
  }

  window.clearTimeout(chartState.appendAnimationTimerId)
  chartState.appendAnimationTimerId = null
}

function getAppendAnimationDelayMs(appendCount: number): number {
  return Math.min(
    appendAnimationMaxDelayMs,
    Math.max(appendAnimationMinDelayMs, appendAnimationTargetDurationMs / appendCount),
  )
}

function canAppendCandles(
  previousCandles: SimulationCandleResponse[] | null,
  nextCandles: SimulationCandleResponse[],
): previousCandles is SimulationCandleResponse[] {
  if (previousCandles === null || previousCandles.length === 0) {
    return false
  }

  if (nextCandles.length < previousCandles.length) {
    return false
  }

  const previousFirstCandle = previousCandles[0]
  const nextFirstCandle = nextCandles[0]
  const previousLastCandle = previousCandles[previousCandles.length - 1]
  const nextPreviousLastCandle = nextCandles[previousCandles.length - 1]

  return (
    isSameCandlePosition(previousFirstCandle, nextFirstCandle) &&
    isSameCandlePosition(previousLastCandle, nextPreviousLastCandle)
  )
}

function getPrependedCandleCount(
  previousCandles: SimulationCandleResponse[] | null,
  nextCandles: SimulationCandleResponse[],
): number {
  if (
    previousCandles === null ||
    previousCandles.length === 0 ||
    nextCandles.length <= previousCandles.length
  ) {
    return 0
  }

  const prependedCount = nextCandles.length - previousCandles.length
  const nextPreviousFirstCandle = nextCandles[prependedCount]
  const nextPreviousLastCandle = nextCandles[nextCandles.length - 1]

  return isSameCandlePosition(previousCandles[0], nextPreviousFirstCandle) &&
    isSameCandlePosition(previousCandles[previousCandles.length - 1], nextPreviousLastCandle)
    ? prependedCount
    : 0
}

function isSameCandlePosition(
  left: SimulationCandleResponse,
  right: SimulationCandleResponse,
): boolean {
  return left.startSequence === right.startSequence && left.endSequence === right.endSequence
}

function getTradeMarkers(
  candles: SimulationCandleResponse[],
  orders: SimulationTradingOrderResponse[],
): SeriesMarker<Time>[] {
  const markers: SeriesMarker<Time>[] = []

  for (const order of orders) {
    if (!isExecutedOrder(order)) {
      continue
    }

    const markerTime = getExecutedOrderCandleTime(candles, order)
    if (markerTime === null) {
      continue
    }

    const isBuy = order.side === 'BUY'
    markers.push({
      color: isBuy ? chartColors.up : chartColors.down,
      id: `order-${order.orderId}`,
      position: isBuy ? 'belowBar' : 'aboveBar',
      shape: isBuy ? 'arrowUp' : 'arrowDown',
      size: 1.15,
      text: isBuy ? 'B' : 'S',
      time: markerTime,
    })
  }

  return markers.sort((left, right) => Number(left.time) - Number(right.time))
}

function getExecutedOrderCandleTime(
  candles: SimulationCandleResponse[],
  order: SimulationTradingOrderResponse,
): Time | null {
  if (order.executedSequence !== null) {
    return findCandleTimeByExecutedSequence(candles, order.executedSequence)
  }

  if (order.executedAt === null) {
    return null
  }

  const candleTime = findCandleTimeByDateTime(candles, order.executedAt)
  return candleTime === null ? null : (candleTime as Time)
}

function findCandleTimeByExecutedSequence(
  candles: SimulationCandleResponse[],
  executedSequence: number,
): Time | null {
  const candleIndex = candles.findIndex(
    (candle) => candle.startSequence <= executedSequence && executedSequence <= candle.endSequence,
  )

  return candleIndex < 0 ? null : ((candleIndex + 1) as Time)
}

function formatChartTickDateTime(time: Time, context: TimeAxisContext): string {
  const timestampMs = getCandleWallClockTimestampMs(time, context)
  if (timestampMs === null) {
    return String(time)
  }

  const date = new Date(timestampMs)
  const hour = date.getUTCHours()
  const minute = date.getUTCMinutes()

  return hour === 0 && minute === 0
    ? `${padTwoDigits(date.getUTCMonth() + 1)}.${padTwoDigits(date.getUTCDate())}`
    : `${padTwoDigits(hour)}:${padTwoDigits(minute)}`
}

function formatChartCrosshairDateTime(time: Time, context: TimeAxisContext): string {
  const timestampMs = getCandleWallClockTimestampMs(time, context)
  if (timestampMs === null) {
    return String(time)
  }

  const date = new Date(timestampMs)
  return `${date.getUTCFullYear()}.${padTwoDigits(date.getUTCMonth() + 1)}.${padTwoDigits(date.getUTCDate())} ${padTwoDigits(date.getUTCHours())}:${padTwoDigits(date.getUTCMinutes())}`
}

function getCandleWallClockTimestampMs(time: Time, context: TimeAxisContext): number | null {
  if (typeof time !== 'number') {
    return null
  }

  const candleIndex = Math.round(time) - 1
  const candle = context.candles[candleIndex]
  if (candle === undefined) {
    return null
  }

  const candleOpenTimestampMs = toWallClockTimestampMs(candle.openTime)
  if (candleOpenTimestampMs !== null) {
    return candleOpenTimestampMs
  }

  const startTimestampMs = toWallClockTimestampMs(context.revealedStartTime)
  return startTimestampMs === null
    ? null
    : startTimestampMs + (candle.startSequence - 1) * millisecondsPerMinute
}

function toWallClockTimestampMs(value: string | null | undefined): number | null {
  if (value === null || value === undefined) {
    return null
  }

  const match = /^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})/.exec(value)
  if (match === null) {
    return null
  }

  const [, year, month, day, hour, minute] = match
  const timestampMs = Date.UTC(
    Number(year),
    Number(month) - 1,
    Number(day),
    Number(hour),
    Number(minute),
  )
  const date = new Date(timestampMs)
  const matchesInput =
    date.getUTCFullYear() === Number(year) &&
    date.getUTCMonth() === Number(month) - 1 &&
    date.getUTCDate() === Number(day) &&
    date.getUTCHours() === Number(hour) &&
    date.getUTCMinutes() === Number(minute)

  return matchesInput ? timestampMs : null
}

function padTwoDigits(value: number): string {
  return String(value).padStart(2, '0')
}

function isExecutedOrder(order: SimulationTradingOrderResponse): boolean {
  const status = order.status.toUpperCase()
  return status === 'EXECUTED' || status === 'FILLED'
}

function removePositionPriceLines(
  candleSeries: ISeriesApi<'Candlestick'>,
  lineSeries: ISeriesApi<'Line'>,
  priceLines: { candle: IPriceLine | null; line: IPriceLine | null },
) {
  if (priceLines.candle !== null) {
    candleSeries.removePriceLine(priceLines.candle)
  }
  if (priceLines.line !== null) {
    lineSeries.removePriceLine(priceLines.line)
  }
}

function toNullableNumber(value: number | string): number | null {
  const numericValue = toNumber(value)
  return Number.isFinite(numericValue) ? numericValue : null
}

function toNumber(value: number | string): number {
  return typeof value === 'number' ? value : Number(value)
}
