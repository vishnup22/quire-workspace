import { createContext, useContext, useMemo, useState, useCallback, type ReactNode } from 'react'
import type { AuthResponse } from './api'

const STORAGE_KEY = 'quire.auth'

type AuthState = AuthResponse | null

type AuthContextValue = {
  auth: AuthState
  setAuth: (auth: AuthState) => void
  logout: () => void
}

const AuthContext = createContext<AuthContextValue | null>(null)

function load(): AuthState {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    return raw ? (JSON.parse(raw) as AuthResponse) : null
  } catch {
    return null
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [auth, setAuthState] = useState<AuthState>(() => load())

  const setAuth = useCallback((next: AuthState) => {
    setAuthState(next)
    if (next) localStorage.setItem(STORAGE_KEY, JSON.stringify(next))
    else localStorage.removeItem(STORAGE_KEY)
  }, [])

  const logout = useCallback(() => setAuth(null), [setAuth])

  const value = useMemo(() => ({ auth, setAuth, logout }), [auth, setAuth, logout])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth outside provider')
  return ctx
}
