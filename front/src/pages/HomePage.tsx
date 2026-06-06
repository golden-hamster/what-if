import { Link } from 'react-router-dom'

const marketRows = [
  { label: 'BTCUSDT', price: '67,420.50', change: '+2.14%', tone: 'positive' },
  { label: 'Volume', price: '18.4K BTC', change: '1m', tone: 'neutral' },
  { label: 'Leverage', price: '1x 2x 5x 10x', change: 'Ready', tone: 'accent' },
]

const simulationRows = [
  { label: 'Seed Market', value: 'Random historical BTC window' },
  { label: 'Mode', value: 'One-way position' },
  { label: 'Stream', value: 'SSE candle feed' },
]

export function HomePage() {
  return (
    <main className="app-shell">
      <header className="top-bar">
        <div className="brand-block">
          <span className="brand-mark" aria-hidden="true">
            WI
          </span>
          <div>
            <p className="eyebrow">What If</p>
            <h1>그때살걸</h1>
          </div>
        </div>

        <nav className="nav-tabs" aria-label="primary">
          <Link to="/" aria-current="page">
            Dashboard
          </Link>
          <Link to="/">Simulation</Link>
          <Link to="/">History</Link>
        </nav>
      </header>

      <section className="trading-layout" aria-label="simulation dashboard">
        <aside className="side-panel">
          <div className="balance-block">
            <span className="label">Account</span>
            <strong>$100,000.00</strong>
          </div>
          <button type="button" className="primary-action">
            새 시뮬레이션
          </button>
        </aside>

        <section className="market-panel">
          <div className="panel-header">
            <div>
              <span className="label">Market</span>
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
              <article className="metric-card" data-tone={row.tone} key={row.label}>
                <span>{row.label}</span>
                <strong>{row.price}</strong>
                <small>{row.change}</small>
              </article>
            ))}
          </div>
        </section>

        <aside className="detail-panel">
          <span className="label">Simulation</span>
          <h2>Session Ready</h2>
          <dl>
            {simulationRows.map((row) => (
              <div key={row.label}>
                <dt>{row.label}</dt>
                <dd>{row.value}</dd>
              </div>
            ))}
          </dl>
        </aside>
      </section>
    </main>
  )
}
