export interface AuthUser {
  userId: number
  username: string
  nickname: string
  role: string
}

export interface AuthSession {
  accessToken: string
  user: AuthUser
}

const AUTH_STORAGE_KEY = 'whatif.auth.v1'

export function readAuthSession(): AuthSession | null {
  if (!canUseStorage()) {
    return null
  }

  const rawValue = window.localStorage.getItem(AUTH_STORAGE_KEY)

  if (rawValue === null) {
    return null
  }

  try {
    const parsedValue = JSON.parse(rawValue) as unknown
    return isAuthSession(parsedValue) ? parsedValue : null
  } catch {
    return null
  }
}

export function saveAuthSession(session: AuthSession) {
  if (canUseStorage()) {
    window.localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(session))
  }
}

export function clearAuthSession() {
  if (canUseStorage()) {
    window.localStorage.removeItem(AUTH_STORAGE_KEY)
  }
}

export function getAccessToken(): string | null {
  return readAuthSession()?.accessToken ?? null
}

function canUseStorage(): boolean {
  return typeof window !== 'undefined' && typeof window.localStorage !== 'undefined'
}

function isAuthSession(value: unknown): value is AuthSession {
  if (typeof value !== 'object' || value === null) {
    return false
  }

  const candidate = value as Partial<AuthSession>

  return typeof candidate.accessToken === 'string' && isAuthUser(candidate.user)
}

function isAuthUser(value: unknown): value is AuthUser {
  if (typeof value !== 'object' || value === null) {
    return false
  }

  const candidate = value as Partial<AuthUser>

  return (
    typeof candidate.userId === 'number' &&
    typeof candidate.username === 'string' &&
    typeof candidate.nickname === 'string' &&
    typeof candidate.role === 'string'
  )
}
