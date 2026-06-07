import { useCallback, useMemo, useState } from 'react'
import type { PropsWithChildren } from 'react'
import type { AuthResponse } from '../api/authApi'
import {
  clearAuthSession,
  readAuthSession,
  saveAuthSession,
  type AuthSession,
} from './authStorage'
import { AuthContext } from './AuthContext'
import type { AuthContextValue } from './AuthContext'

export function AuthProvider({ children }: PropsWithChildren) {
  const [session, setSession] = useState<AuthSession | null>(() => readAuthSession())

  const signIn = useCallback((response: AuthResponse) => {
    const nextSession: AuthSession = {
      accessToken: response.accessToken,
      user: {
        userId: response.userId,
        username: response.username,
        nickname: response.nickname,
        role: response.role,
      },
    }

    saveAuthSession(nextSession)
    setSession(nextSession)
  }, [])

  const signOut = useCallback(() => {
    clearAuthSession()
    setSession(null)
  }, [])

  const value = useMemo<AuthContextValue>(
    () => ({
      isAuthenticated: session !== null,
      session,
      signIn,
      signOut,
      user: session?.user ?? null,
    }),
    [session, signIn, signOut],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
