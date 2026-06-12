import { Link } from 'react-router-dom'
import { useAuth } from '../shared/auth/useAuth'
import { UserMenu } from '../shared/components/UserMenu'

const visualCandles = [
  { height: 44, offset: 44, tone: 'up' },
  { height: 72, offset: 18, tone: 'up' },
  { height: 56, offset: 34, tone: 'down' },
  { height: 96, offset: 8, tone: 'down' },
  { height: 64, offset: 38, tone: 'up' },
  { height: 110, offset: 0, tone: 'up' },
  { height: 78, offset: 28, tone: 'down' },
  { height: 52, offset: 58, tone: 'up' },
]

const flowItems = [
  {
    title: '어느 날인지 모른 채 시작',
    description: '랜덤으로 선택된 BTCUSDT 과거 구간에 들어가지만, 실제 날짜는 가려집니다.',
  },
  {
    title: '차트와 거래량만 믿고 결정',
    description: '뉴스도, 연도도 없습니다. 눈앞의 캔들 흐름만 보고 진입과 정리를 선택합니다.',
  },
  {
    title: '포지션을 끝까지 관리',
    description: '현재 포지션과 계좌 상태를 보며 더 버틸지, 정리할지 직접 판단합니다.',
  },
]

const featureItems = ['날짜 비공개 과거 구간', '1x · 5x · 10x · 30x 진행', '한 번에 하나의 포지션']

export function HomePage() {
  const { isAuthenticated } = useAuth()
  const primaryLink = isAuthenticated ? '/simulation' : '/auth'
  const primaryText = isAuthenticated ? '이어 하러 가기' : '시작하러 가기'

  return (
    <main className="app-shell">
      <header className="app-header">
        <Link className="brand-block" to="/">
          <span className="brand-mark" aria-hidden="true">
            WI
          </span>
          <div>
            <p className="eyebrow">What If</p>
            <h1>그때살걸</h1>
          </div>
        </Link>

        <nav className="nav-actions" aria-label="primary">
          <UserMenu />
        </nav>
      </header>

      <section className="home-layout" aria-label="그때살걸 소개">
        <section className="home-hero">
          <div className="hero-copy">
            <p className="eyebrow">Past Market, No Date</p>
            <h2 className="hero-title">그날의 차트만 보고, 지금의 판단으로 승부하세요</h2>
            <p className="hero-description">
              그때살걸은 실제 Binance BTCUSDT 과거 캔들을 시간처럼 흘려보내고, 날짜 정보
              없이 가격과 거래량만으로 매매를 결정하는 트레이딩 시뮬레이션입니다.
            </p>

            <div className="hero-actions">
              <Link className="primary-action hero-primary-action" to={primaryLink}>
                {primaryText}
              </Link>
              <a className="secondary-action" href="#how-it-works">
                어떻게 진행되나요
              </a>
            </div>

            <ul className="hero-feature-list" aria-label="서비스 핵심">
              {featureItems.map((feature) => (
                <li key={feature}>{feature}</li>
              ))}
            </ul>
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
                  style={{ height: candle.height, marginTop: candle.offset }}
                />
              ))}
            </div>
            <div className="visual-bottom">
              <span>날짜 비공개</span>
              <strong>그때살걸</strong>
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
