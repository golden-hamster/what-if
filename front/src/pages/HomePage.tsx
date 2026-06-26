import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import {
  activeSimulationQueryKey,
  getMyActiveSimulation,
} from '../shared/api/simulationApi'
import { useAuth } from '../shared/auth/useAuth'
import { UserMenu } from '../shared/components/UserMenu'

const visualCandles = [
  { bodyHeight: 34, bodyOffset: 36, tone: 'up', wickHeight: 82, wickOffset: 42 },
  { bodyHeight: 56, bodyOffset: 22, tone: 'up', wickHeight: 92, wickOffset: 22 },
  { bodyHeight: 42, bodyOffset: 26, tone: 'down', wickHeight: 76, wickOffset: 34 },
  { bodyHeight: 76, bodyOffset: 18, tone: 'down', wickHeight: 118, wickOffset: 10 },
  { bodyHeight: 48, bodyOffset: 34, tone: 'up', wickHeight: 96, wickOffset: 36 },
  { bodyHeight: 86, bodyOffset: 14, tone: 'up', wickHeight: 128, wickOffset: 0 },
  { bodyHeight: 62, bodyOffset: 18, tone: 'down', wickHeight: 106, wickOffset: 28 },
  { bodyHeight: 38, bodyOffset: 30, tone: 'down', wickHeight: 78, wickOffset: 50 },
  { bodyHeight: 22, bodyOffset: 42, tone: 'up', wickHeight: 70, wickOffset: 62 },
  { bodyHeight: 46, bodyOffset: 20, tone: 'up', wickHeight: 88, wickOffset: 38 },
]

const flowItems = [
  {
    title: '날짜를 모른 채 시작',
    description: '랜덤으로 선택된 BTCUSDT 과거 구간에서 시작합니다. 실제 날짜는 끝날 때까지 보이지 않습니다.',
  },
  {
    title: '가격과 거래량만 보고 판단',
    description: '뉴스나 연도 힌트 없이 캔들 흐름만 보고 진입, 추가 매수, 정리를 선택합니다.',
  },
  {
    title: '포지션을 직접 관리',
    description: '계좌와 포지션 상태를 확인하면서 버틸지, 줄일지, 종료할지 결정합니다.',
  },
]

export function HomePage() {
  const { isAuthenticated } = useAuth()
  const activeSimulationQuery = useQuery({
    enabled: isAuthenticated,
    queryFn: getMyActiveSimulation,
    queryKey: activeSimulationQueryKey,
    retry: false,
  })
  const activeSimulationId = activeSimulationQuery.data?.simulationId
  const primaryLink =
    isAuthenticated && activeSimulationId !== undefined
      ? `/simulation/${activeSimulationId}`
      : isAuthenticated
        ? '/simulation'
        : '/auth'
  const primaryText = isAuthenticated ? '계속하기' : '시작하러 가기'

  return (
    <main className="app-shell">
      <header className="app-header">
        <Link className="brand-block" to="/">
          <h1>그때살걸</h1>
        </Link>

        <nav className="nav-actions" aria-label="primary">
          <UserMenu />
        </nav>
      </header>

      <section className="home-layout" aria-label="그때살걸 소개">
        <section className="home-hero">
          <div className="hero-copy">
            <p className="eyebrow">Past Market, No Date</p>
            <h2 className="hero-title">날짜 없이 차트만 보고 거래하세요</h2>
            <p className="hero-description">
              실제 Binance BTCUSDT 과거 캔들을 기반으로 합니다. 날짜 정보 없이 가격과
              거래량만 보고 진입과 정리를 결정하세요.
            </p>

            <div className="hero-actions">
              <Link className="primary-action hero-primary-action" to={primaryLink}>
                {primaryText}
              </Link>
            </div>
          </div>

          <div className="hero-visual" aria-hidden="true">
            <div className="visual-toolbar">
              <span>BTCUSDT</span>
              <span>1m</span>
            </div>
            <div className="visual-chart">
              {visualCandles.map((candle, index) => (
                <span
                  className="visual-candle"
                  data-tone={candle.tone}
                  key={`${candle.tone}-${index}`}
                  style={{ height: candle.wickHeight, marginTop: candle.wickOffset }}
                >
                  <span className="visual-candle-wick" />
                  <span
                    className="visual-candle-body"
                    style={{ height: candle.bodyHeight, top: candle.bodyOffset }}
                  />
                </span>
              ))}
            </div>
            <div className="visual-bottom">
              <span>날짜 비공개</span>
            </div>
          </div>
        </section>

        <section className="home-flow" id="how-it-works" aria-label="진행 방식">
          {flowItems.map((item, index) => (
            <article className="flow-item" key={item.title}>
              <span>{String(index + 1).padStart(2, '0')}</span>
              <h3>{item.title}</h3>
              <p>{item.description}</p>
            </article>
          ))}
        </section>
      </section>
    </main>
  )
}
