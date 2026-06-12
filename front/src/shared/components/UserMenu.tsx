import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'

export function UserMenu() {
  const navigate = useNavigate()
  const { isAuthenticated, signOut, user } = useAuth()
  const displayName = user?.nickname ?? user?.username ?? '로그인'

  function handleLogout() {
    signOut()
    navigate('/auth', { replace: true })
  }

  if (!isAuthenticated) {
    return (
      <Link className="user-menu-login" to="/auth">
        로그인
      </Link>
    )
  }

  return (
    <details className="user-menu">
      <summary className="user-menu-toggle" aria-label="사용자 메뉴">
        <span className="user-menu-name">{displayName}</span>
      </summary>
      <div className="user-menu-panel">
        <Link to="/simulation">대시보드</Link>
        <button onClick={handleLogout} type="button">
          로그아웃
        </button>
      </div>
    </details>
  )
}
