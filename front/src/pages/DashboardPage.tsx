import { useQuery } from '@tanstack/react-query'
import type { KeyboardEvent, MouseEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  getMySimulations,
  simulationHistoryQueryKey,
  type SimulationListItemResponse,
} from '../shared/api/simulationApi'
import { ApiError } from '../shared/api/httpClient'
import { useAuth } from '../shared/auth/useAuth'
import { AiSummaryPanel } from '../shared/components/AiSummaryPanel'
import { UserMenu } from '../shared/components/UserMenu'

const usdFormatter = new Intl.NumberFormat('en-US', {
  currency: 'USD',
  maximumFractionDigits: 2,
  minimumFractionDigits: 2,
  style: 'currency',
})

const numberFormatter = new Intl.NumberFormat('en-US', {
  maximumFractionDigits: 2,
  minimumFractionDigits: 0,
})

const percentFormatter = new Intl.NumberFormat('en-US', {
  maximumFractionDigits: 2,
  minimumFractionDigits: 2,
  signDisplay: 'exceptZero',
})

export function DashboardPage() {
  const { user } = useAuth()
  const displayName = user?.nickname ?? user?.username ?? '사용자'
  const simulationsQuery = useQuery({
    queryFn: getMySimulations,
    queryKey: simulationHistoryQueryKey,
    retry: false,
  })

  const simulations = simulationsQuery.data?.simulations ?? []
  const activeSimulation = simulations.find((simulation) => simulation.status === 'ACTIVE') ?? null
  const closedSimulations = simulations.filter((simulation) => simulation.status === 'CLOSED')
  const bestSimulation = findBestSimulation(closedSimulations)

  return (
    <main className="app-shell dashboard-shell">
      <header className="app-header">
        <Link className="brand-block" to="/">
          <h1>그때살걸</h1>
        </Link>
        <UserMenu />
      </header>

      <section className="dashboard-layout">
        <section className="dashboard-hero">
          <div className="dashboard-copy">
            <p className="eyebrow">Simulation Records</p>
            <h2>플레이 기록</h2>
            <p className="muted-text">
              {displayName}님의 종료된 시뮬레이션 결과와 진행 중인 플레이를 한 곳에서
              확인합니다.
            </p>
          </div>
          <Link className="primary-action dashboard-primary-action" to="/simulation">
            시뮬레이션 진입
          </Link>
        </section>

        <section className="dashboard-summary-grid" aria-label="시뮬레이션 요약">
          <SummaryCard label="Total" value={String(simulations.length)} />
          <SummaryCard label="Active" value={String(activeSimulation === null ? 0 : 1)} />
          <SummaryCard label="Closed" value={String(closedSimulations.length)} />
          <SummaryCard
            label="Best Return"
            tone={getToneFromNumber(bestSimulation?.profitRate ?? null)}
            value={formatPercent(bestSimulation?.profitRate ?? null)}
          />
        </section>

        {simulationsQuery.isLoading ? (
          <section className="dashboard-panel">
            <p className="status-message">시뮬레이션 기록 조회 중</p>
          </section>
        ) : null}

        {simulationsQuery.isError ? (
          <section className="feedback-panel" role="alert">
            <strong>시뮬레이션 기록을 불러오지 못했습니다.</strong>
            <p>{getErrorMessage(simulationsQuery.error)}</p>
            <button
              className="secondary-action"
              onClick={() => void simulationsQuery.refetch()}
              type="button"
            >
              다시 시도
            </button>
          </section>
        ) : null}

        {!simulationsQuery.isLoading && !simulationsQuery.isError && simulations.length === 0 ? (
          <section className="empty-state dashboard-empty-state">
            <strong>아직 시뮬레이션 기록이 없습니다.</strong>
            <p>랜덤 과거 구간으로 진입해 첫 플레이를 시작해 보세요.</p>
            <Link className="primary-action" to="/simulation">
              시작하기
            </Link>
          </section>
        ) : null}

        {simulations.length > 0 ? (
          <section className="dashboard-panel">
            <div className="dashboard-section-header">
              <div>
                <p className="eyebrow">History</p>
                <h2>시뮬레이션 기록</h2>
              </div>
              <span>{simulations.length} games</span>
            </div>

            <div className="simulation-history-list">
              {simulations.map((simulation) => (
                <SimulationHistoryCard key={simulation.simulationId} simulation={simulation} />
              ))}
            </div>
          </section>
        ) : null}
      </section>
    </main>
  )
}

interface SummaryCardProps {
  label: string
  tone?: 'negative' | 'neutral' | 'positive'
  value: string
}

function SummaryCard({ label, tone = 'neutral', value }: SummaryCardProps) {
  return (
    <article className="summary-card">
      <span>{label}</span>
      <strong data-tone={tone}>{value}</strong>
    </article>
  )
}

interface SimulationHistoryCardProps {
  simulation: SimulationListItemResponse
}

function SimulationHistoryCard({ simulation }: SimulationHistoryCardProps) {
  const navigate = useNavigate()
  const isActive = simulation.status === 'ACTIVE'
  const stats = simulation.stats
  const simulationPath = `/simulation/${simulation.simulationId}`

  function handleCardClick(event: MouseEvent<HTMLElement>) {
    if (isInteractiveElement(event.target)) {
      return
    }

    navigate(simulationPath)
  }

  function handleCardKeyDown(event: KeyboardEvent<HTMLElement>) {
    if (event.target !== event.currentTarget) {
      return
    }

    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault()
      navigate(simulationPath)
    }
  }

  return (
    <article
      aria-label={`${simulation.assetSymbol} Simulation #${simulation.simulationId} ${isActive ? '진행 화면으로 이동' : '결과 화면으로 이동'}`}
      className="simulation-history-card"
      onClick={handleCardClick}
      onKeyDown={handleCardKeyDown}
      role="link"
      tabIndex={0}
    >
      <div className="history-card-main">
        <div>
          <span className="history-status" data-status={simulation.status}>
            {isActive ? '진행 중' : '종료'}
          </span>
          <h3>{simulation.assetSymbol} Simulation #{simulation.simulationId}</h3>
          <p>
            {isActive
              ? '현재 진행 중인 시뮬레이션입니다.'
              : `${formatDateTime(simulation.startTime)} - ${formatDateTime(simulation.endTime)}`}
          </p>
        </div>

        {isActive ? (
          <Link className="primary-action history-action" to={simulationPath}>
            계속 진행
          </Link>
        ) : null}
      </div>

      <dl className="history-metrics">
        <Metric label="Initial" value={formatUsd(simulation.initialAsset)} />
        <Metric label="Final" value={formatUsd(simulation.finalAsset)} />
        <Metric
          label="Return"
          tone={getToneFromNumber(simulation.profitRate)}
          value={formatPercent(simulation.profitRate)}
        />
        <Metric label="Closed" value={formatDateTime(simulation.closedAt)} />
        <Metric label="Trades" value={formatNumber(stats?.tradeCount ?? null)} />
        <Metric label="Win Rate" value={formatWinRate(stats)} />
        <Metric label="Avg Lev." value={formatLeverage(stats?.avgLeverage ?? null)} />
        <Metric label="Liq." value={formatNumber(stats?.liquidationCount ?? null)} />
      </dl>

      {stats != null ? (
        <div className="history-stats-strip">
          <span>Market {formatPercent(stats.marketReturn)}</span>
          <span>Max Profit {formatUsd(stats.maxProfitAmount)}</span>
          <span>Max Loss {formatUsd(stats.maxLossAmount)}</span>
        </div>
      ) : null}

      {!isActive ? (
        <AiSummaryPanel autoRefresh={false} simulationId={simulation.simulationId} variant="compact" />
      ) : null}
    </article>
  )
}

function isInteractiveElement(target: EventTarget | null): boolean {
  return (
    target instanceof HTMLElement &&
    target.closest('a, button, input, select, textarea, summary, [role="button"]') !== null
  )
}

interface MetricProps {
  label: string
  tone?: 'negative' | 'neutral' | 'positive'
  value: string
}

function Metric({ label, tone = 'neutral', value }: MetricProps) {
  return (
    <div>
      <dt>{label}</dt>
      <dd data-tone={tone}>{value}</dd>
    </div>
  )
}

function findBestSimulation(
  simulations: SimulationListItemResponse[],
): SimulationListItemResponse | null {
  let bestSimulation: SimulationListItemResponse | null = null
  let bestProfitRate = Number.NEGATIVE_INFINITY

  for (const simulation of simulations) {
    const profitRate = toNullableNumber(simulation.profitRate)

    if (profitRate !== null && profitRate > bestProfitRate) {
      bestProfitRate = profitRate
      bestSimulation = simulation
    }
  }

  return bestSimulation
}

function formatUsd(value: number | string | null | undefined): string {
  const numericValue = toNullableNumber(value)
  return numericValue === null ? '-' : usdFormatter.format(numericValue)
}

function formatNumber(value: number | string | null | undefined): string {
  const numericValue = toNullableNumber(value)
  return numericValue === null ? '-' : numberFormatter.format(numericValue)
}

function formatPercent(value: number | string | null | undefined): string {
  const numericValue = toNullableNumber(value)
  return numericValue === null ? '-' : `${percentFormatter.format(numericValue)}%`
}

function formatLeverage(value: number | string | null | undefined): string {
  const numericValue = toNullableNumber(value)
  return numericValue === null ? '-' : `${numberFormatter.format(numericValue)}x`
}

function formatWinRate(stats: SimulationListItemResponse['stats']): string {
  if (stats == null || stats.tradeCount === 0) {
    return '-'
  }

  return formatPercent((stats.winCount / stats.tradeCount) * 100)
}

function formatDateTime(value: string | null | undefined): string {
  if (value == null || value.length === 0) {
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

function getToneFromNumber(
  value: number | string | null | undefined,
): 'negative' | 'neutral' | 'positive' {
  const numericValue = toNullableNumber(value)

  if (numericValue === null || numericValue === 0) {
    return 'neutral'
  }

  return numericValue > 0 ? 'positive' : 'negative'
}

function getErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    return error.message
  }

  if (error instanceof Error) {
    return error.message
  }

  return '요청을 처리하지 못했습니다.'
}

function toNullableNumber(value: number | string | null | undefined): number | null {
  if (value == null) {
    return null
  }

  const numericValue = typeof value === 'number' ? value : Number(value)
  return Number.isFinite(numericValue) ? numericValue : null
}
