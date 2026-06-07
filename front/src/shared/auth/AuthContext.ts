import { createContext } from 'react'
import type { AuthSession, AuthUser } from './authStorage'
import type { AuthResponse } from '../api/authApi'

export interface AuthContextValue {
  isAuthenticated: boolean
  session: AuthSession | null
  signIn: (response: AuthResponse) => void
  signOut: () => void
  user: AuthUser | null
}

export const AuthContext = createContext<AuthContextValue | null>(null)
