import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useNavigate } from 'react-router-dom'
import {
  createSimulation,
  getMySimulation,
  mySimulationQueryKey,
} from '../shared/api/simulationApi'
import type { SimulationResponse } from '../shared/api/simulationApi'
import { ApiError } from '../shared/api/httpClient'
import { useAuth } from '../shared/auth/useAuth'

const usdFormatter = new Intl.NumberFormat('en-US', {
  currency: 'USD',
  maximumFractionDigits: 2,
  style: 'currency',
})

export function SimulationEntryPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { signOut, user } = useAuth()

  const simulationQuery = useQuery<SimulationResponse, Error>({
    queryFn: getMySimulation,
    queryKey: mySimulationQueryKey,
    retry: false,
  })

  const createMutation = useMutation<SimulationResponse, Error>({
    mutationFn: createSimulation,
    onError: (error) => {
      if (error instanceof ApiError && error.status === 409) {
        void queryClient
          .fetchQuery({
            queryFn: getMySimulation,
            queryKey: mySimulationQueryKey,
          })
          .then((existingSimulation) => {
            navigate(`/trade/${existingSimulation.simulationId}`)
          })
          .catch(() => {
            void queryClient.invalidateQueries({ queryKey: mySimulationQueryKey })
          })
      }
    },
    onSuccess: (simulation) => {
      queryClient.setQueryData(mySimulationQueryKey, simulation)
      navigate(`/trade/${simulation.simulationId}`)
    },
  })

  const isEmpty = simulationQuery.error instanceof ApiError && simulationQuery.error.status === 404
  const hasBlockingError = simulationQuery.error !== null && !isEmpty
  const createErrorMessage = getErrorMessage(createMutation.error)

  function handleLogout() {
    signOut()
    navigate('/auth', { replace: true })
  }

  function handleContinue(simulation: SimulationResponse) {
    navigate(`/trade/${simulation.simulationId}`)
  }

  return (
    <main className="app-shell">
      <header className="app-header">
        <div className="brand-block">
          <span className="brand-mark" aria-hidden="true">
            WI
          </span>
          <div>
            <p className="eyebrow">Simulation</p>
            <h1>시뮬레이션 진입</h1>
          </div>
        </div>
        <div className="session-actions">
          <span>{user?.nickname ?? user?.username}</span>
          <button className="ghost-button" onClick={handleLogout} type="button">
            로그아웃
          </button>
        </div>
      </header>

      <section className="entry-layout">
        <section className="intro-panel">
          <p className="eyebrow">BTCUSDT</p>
          <h2>랜덤 과거 시장 구간으로 진입합니다</h2>
          <p className="muted-text">
            현재는 한 사용자당 하나의 시뮬레이션만 사용할 수 있습니다. 이미 생성된
            시뮬레이션이 있으면 이어서 진행합니다.
          </p>

          {simulationQuery.isLoading ? <p className="status-message">시뮬레이션 확인 중</p> : null}

          {hasBlockingError ? (
            <div className="feedback-panel" role="alert">
              <strong>시뮬레이션 상태를 불러오지 못했습니다.</strong>
              <p>{getErrorMessage(simulationQuery.error)}</p>
              <button
                className="secondary-action"
                onClick={() => void simulationQuery.refetch()}
                type="button"
              >
                다시 시도
              </button>
            </div>
          ) : null}

          {isEmpty ? (
            <div className="entry-action">
              <p className="status-message">진행 중인 시뮬레이션이 없습니다.</p>
              <button
                className="primary-action"
                disabled={createMutation.isPending}
                onClick={() => createMutation.mutate()}
                type="button"
              >
                {createMutation.isPending ? '생성 중' : '시뮬레이션 시작'}
              </button>
            </div>
          ) : null}

          {simulationQuery.data !== undefined ? (
            <div className="entry-action">
              <p className="status-message">진행 중인 시뮬레이션이 있습니다.</p>
              <button
                className="primary-action"
                onClick={() => handleContinue(simulationQuery.data)}
                type="button"
              >
                계속 진행
              </button>
            </div>
          ) : null}

          {createErrorMessage !== null ? <p className="error-message">{createErrorMessage}</p> : null}
        </section>

        <aside className="detail-panel">
          <span className="label">Account</span>
          <h2>{user?.nickname ?? '사용자'}</h2>
          <dl>
            <div>
              <dt>Initial balance</dt>
              <dd>100,000 USD</dd>
            </div>
            <div>
              <dt>Asset</dt>
              <dd>{simulationQuery.data?.assetSymbol ?? 'BTC'}</dd>
            </div>
            <div>
              <dt>Status</dt>
              <dd>{simulationQuery.data?.status ?? 'Ready'}</dd>
            </div>
            <div>
              <dt>Initial asset</dt>
              <dd>{formatUsd(simulationQuery.data?.initialAsset ?? 100000)}</dd>
            </div>
          </dl>
        </aside>
      </section>
    </main>
  )
}

function formatUsd(value: number | string): string {
  const numericValue = typeof value === 'number' ? value : Number(value)
  return Number.isFinite(numericValue) ? usdFormatter.format(numericValue) : String(value)
}

function getErrorMessage(error: Error | null): string | null {
  if (error === null) {
    return null
  }

  if (error instanceof ApiError) {
    return error.message
  }

  return '요청을 처리하지 못했습니다.'
}
