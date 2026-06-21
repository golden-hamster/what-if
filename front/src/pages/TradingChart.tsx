import { useEffect, useMemo, useRef } from 'react'
import {
  CandlestickSeries,
  ColorType,
  createChart,
  HistogramSeries,
  LineSeries,
  type CandlestickData,
  type HistogramData,
  type IChartApi,
  type ISeriesApi,
  type LineData,
  type Time,
} from 'lightweight-charts'
import type { SimulationCandleResponse } from '../shared/api/simulationApi'

interface TradingChartProps {
  candles: SimulationCandleResponse[]
  mode: 'candle' | 'line'
}

interface TradingChartData {
  candleData: CandlestickData<Time>[]
  lineData: LineData<Time>[]
  volumeData: HistogramData<Time>[]
}

const chartColors = {
  background: '#0b0e11',
  down: '#f6465d',
  grid: '#2b3139',
  muted: '#929aa5',
  text: '#eaecef',
  up: '#0ecb81',
}

export function TradingChart({ candles, mode }: TradingChartProps) {
  const containerRef = useRef<HTMLDivElement | null>(null)
  const chartRef = useRef<IChartApi | null>(null)
  const candleSeriesRef = useRef<ISeriesApi<'Candlestick'> | null>(null)
  const lineSeriesRef = useRef<ISeriesApi<'Line'> | null>(null)
  const volumeSeriesRef = useRef<ISeriesApi<'Histogram'> | null>(null)
  const chartData = useMemo(() => getTradingChartData(candles), [candles])

  useEffect(() => {
    if (containerRef.current === null) {
      return
    }

    const chart = createChart(containerRef.current, {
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
        rightOffset: 8,
        secondsVisible: false,
        tickMarkFormatter: (time: Time) => String(time),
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

    return () => {
      chart.remove()
      chartRef.current = null
      candleSeriesRef.current = null
      lineSeriesRef.current = null
      volumeSeriesRef.current = null
    }
  }, [])

  useEffect(() => {
    const chart = chartRef.current
    const candleSeries = candleSeriesRef.current
    const lineSeries = lineSeriesRef.current
    const volumeSeries = volumeSeriesRef.current

    if (
      chart === null ||
      candleSeries === null ||
      lineSeries === null ||
      volumeSeries === null
    ) {
      return
    }

    candleSeries.setData(chartData.candleData)
    lineSeries.setData(chartData.lineData)
    volumeSeries.setData(chartData.volumeData)
    candleSeries.applyOptions({ visible: mode === 'candle' })
    lineSeries.applyOptions({ visible: mode === 'line' })
    chart.timeScale().fitContent()
  }, [chartData, mode])

  return (
    <div
      aria-label={mode === 'candle' ? '표시 중인 캔들 OHLC 흐름' : '표시 중인 캔들 종가 흐름'}
      className="candle-chart trading-view-chart"
      ref={containerRef}
    />
  )
}

function getTradingChartData(candles: SimulationCandleResponse[]): TradingChartData {
  const candleData: CandlestickData<Time>[] = []
  const lineData: LineData<Time>[] = []
  const volumeData: HistogramData<Time>[] = []

  for (let index = 0; index < candles.length; index += 1) {
    const candle = candles[index]
    const time = (index + 1) as Time
    const open = toNumber(candle.openPrice)
    const high = toNumber(candle.highPrice)
    const low = toNumber(candle.lowPrice)
    const close = toNumber(candle.closePrice)
    const isPositive = close >= open

    candleData.push({
      close,
      high,
      low,
      open,
      time,
    })
    lineData.push({
      time,
      value: close,
    })
    volumeData.push({
      color: isPositive ? 'rgba(14, 203, 129, 0.5)' : 'rgba(246, 70, 93, 0.5)',
      time,
      value: toNumber(candle.volume),
    })
  }

  return {
    candleData,
    lineData,
    volumeData,
  }
}

function toNumber(value: number | string): number {
  return typeof value === 'number' ? value : Number(value)
}
