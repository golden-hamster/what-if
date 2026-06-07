import { Link } from 'react-router-dom'
import { useAuth } from '../shared/auth/useAuth'

const marketRows = [
  { label: 'Market', price: 'BTCUSDT', change: 'Historical', tone: 'neutral' },
  { label: 'Timeframe', price: '1m', change: 'Ready', tone: 'accent' },
  { label: 'Mode', price: 'One-way', change: 'Single open position', tone: 'positive' },
]

const simulationRows = [
  { label: 'Initial balance', value: '100,000 USD' },
  { label: 'Leverage', value: '1x to 100x' },
  { label: 'Flow', value: 'Start or continue your simulation' },
]

export function HomePage() {
  const { isAuthenticated } = useAuth()
  const primaryLink = isAuthenticated ? '/simulation' : '/auth'
  const primaryText = isAuthenticated ? '시뮬레이션으로 이동' : '로그인하고 시작'

  return (
    <main className="app-shell">
      <header className="app-header">
        <div className="brand-block">
          <span className="brand-mark" aria-hidden="true">
            WI
          </span>
          <div>
            <p className="eyebrow">What If</p>
            <h1>그때살걸</h1>
          </div>
        </div>

        <nav className="nav-actions" aria-label="primary">
          <Link to="/" aria-current="page">
            홈
          </Link>
          <Link to="/simulation">시뮬레이션</Link>
          <Link className="primary-link" to={primaryLink}>
            {primaryText}
          </Link>
        </nav>
      </header>

      <section className="home-layout" aria-label="simulation entry">
        <section className="intro-panel">
          <p className="eyebrow">What If Trading</p>
          <h2>과거 BTC 시장 한가운데서 바로 시작합니다</h2>
          <p className="muted-text">
            실제 날짜는 숨기고, 차트 흐름과 거래량만 보고 레버리지 포지션을 판단하는 모의
            트레이딩 서비스입니다.
          </p>
          <div className="action-row">
            <Link className="primary-action" to={primaryLink}>
              {primaryText}
            </Link>
            <Link className="secondary-action" to="/simulation">
              진행 상태 확인
            </Link>
          </div>
        </section>

        <section className="market-panel">
          <div className="panel-header">
            <div>
              <span className="label">Preview</span>
              <h2>BTCUSDT</h2>
            </div>
            <span className="status-pill">1m</span>
          </div>

          <div className="sparkline" aria-hidden="true">
            <svg viewBox="0 0 520 160">
              <polyline points="0,124 42,116 83,126 124,94 166,100 207,72 249,82 290,50 332,66 373,38 415,48 456,32 520,20" />
              <g>
                <rect x="44" y="78" width="10" height="50" />
                <rect x="128" y="64" width="10" height="42" />
                <rect x="252" y="48" width="10" height="48" />
                <rect x="376" y="32" width="10" height="56" />
                <rect x="458" y="18" width="10" height="44" />
              </g>
            </svg>
          </div>

          <div className="market-grid">
            {marketRows.map((row) => (
              <article className="metric-tile" data-tone={row.tone} key={row.label}>
                <span>{row.label}</span>
                <strong>{row.price}</strong>
                <small>{row.change}</small>
              </article>
            ))}
          </div>
        </section>

        <section className="detail-panel">
          <span className="label">Session</span>
          <h2>Session Ready</h2>
          <dl>
            {simulationRows.map((row) => (
              <div key={row.label}>
                <dt>{row.label}</dt>
                <dd>{row.value}</dd>
              </div>
            ))}
          </dl>
        </section>
      </section>
    </main>
  )
}
