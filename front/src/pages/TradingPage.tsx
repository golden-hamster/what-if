import { Link, useParams } from 'react-router-dom'
import { useAuth } from '../shared/auth/useAuth'

const placeholderMetrics = [
  { label: 'Market', value: 'BTCUSDT' },
  { label: 'Timeframe', value: '1m' },
  { label: 'Mode', value: 'One-way' },
  { label: 'Leverage', value: '1x to 100x' },
]

export function TradingPage() {
  const { simulationId } = useParams()
  const { user } = useAuth()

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
        <Link className="secondary-action" to="/simulation">
          진입 화면
        </Link>
      </header>

      <section className="trading-placeholder">
        <section className="market-panel">
          <div className="panel-header">
            <div>
              <span className="label">Chart</span>
              <h2>차트와 주문 기능은 다음 작업에서 연결합니다</h2>
            </div>
            <span className="status-pill">Ready</span>
          </div>

          <div className="sparkline" aria-hidden="true">
            <svg viewBox="0 0 520 160">
              <polyline points="0,116 44,120 88,104 132,110 176,86 220,92 264,54 308,68 352,40 396,48 440,30 520,36" />
              <g>
                <rect x="48" y="86" width="10" height="42" />
                <rect x="136" y="70" width="10" height="38" />
                <rect x="224" y="58" width="10" height="48" />
                <rect x="312" y="42" width="10" height="52" />
                <rect x="444" y="24" width="10" height="46" />
              </g>
            </svg>
          </div>
        </section>

        <aside className="detail-panel">
          <span className="label">Session</span>
          <h2>{user?.nickname ?? user?.username}</h2>
          <dl>
            {placeholderMetrics.map((metric) => (
              <div key={metric.label}>
                <dt>{metric.label}</dt>
                <dd>{metric.value}</dd>
              </div>
            ))}
          </dl>
        </aside>
      </section>
    </main>
  )
}
