import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { apiRequest, configureApiAuth } from '../services/apiClient.js'
import { AuthContext } from './auth.js'

const SESSION_KEY = 'hiretrack.session.v1'
const validRoles = new Set(['STUDENT', 'RECRUITER', 'ADMIN'])

function readSession() {
  try {
    const raw = sessionStorage.getItem(SESSION_KEY)
    if (!raw) return null
    const session = JSON.parse(raw)
    if (!session?.accessToken || !session?.user || !validRoles.has(session.user.role)
      || !Number.isFinite(session.expiresAt) || session.expiresAt <= Date.now()) {
      sessionStorage.removeItem(SESSION_KEY)
      return null
    }
    return session
  } catch {
    try { sessionStorage.removeItem(SESSION_KEY) } catch { /* Storage may be unavailable. */ }
    return null
  }
}

function saveSession(response) {
  if (response?.tokenType?.toLowerCase() !== 'bearer'
    || typeof response.accessToken !== 'string'
    || !response.accessToken
    || !Number.isFinite(response.expiresInSeconds)
    || !response.user?.id
    || !validRoles.has(response.user.role)) {
    throw new Error('The server returned an invalid sign-in response. Please try again.')
  }
  const session = {
    accessToken: response.accessToken,
    expiresAt: Date.now() + response.expiresInSeconds * 1000,
    user: { ...response.user, mustChangePassword: response.mustChangePassword === true },
  }
  sessionStorage.setItem(SESSION_KEY, JSON.stringify(session))
  return session
}

export function AuthProvider({ children }) {
  const [session, setSession] = useState(null)
  const [isLoading, setIsLoading] = useState(true)
  const tokenRef = useRef(null)

  const clearSession = useCallback(() => {
    tokenRef.current = null
    setSession(null)
    try { sessionStorage.removeItem(SESSION_KEY) } catch { /* Storage may be unavailable. */ }
  }, [])

  useEffect(() => {
    configureApiAuth({ getToken: () => tokenRef.current, onUnauthorized: clearSession })
  }, [clearSession])

  useEffect(() => {
    const restored = readSession()
    const restoreTask = window.queueMicrotask || queueMicrotask
    let mounted = true
    restoreTask(() => {
      if (!mounted) return
      tokenRef.current = restored?.accessToken ?? null
      setSession(restored)
      setIsLoading(false)
    })
    return () => { mounted = false }
  }, [])

  const login = useCallback(async (credentials, expectedRole) => {
    const response = await apiRequest('/auth/login', { method: 'POST', body: credentials, auth: false })
    if (expectedRole && validRoles.has(response?.user?.role) && response.user.role !== expectedRole) {
      const roleNames = { STUDENT: 'student', RECRUITER: 'recruiter', ADMIN: 'administrator' }
      const error = new Error(`This account is set up as a ${roleNames[response.user.role]}. Use the ${roleNames[response.user.role]} login instead.`)
      error.code = 'ROLE_MISMATCH'
      throw error
    }
    const saved = saveSession(response)
    tokenRef.current = saved.accessToken
    setSession(saved)
      return saved.user
  }, [])

  const logout = useCallback(() => {
    clearSession()
  }, [clearSession])

  const value = useMemo(() => ({
    user: session?.user ?? null,
    isAuthenticated: Boolean(session?.accessToken && session?.user),
    isLoading,
    login,
    logout,
  }), [session, isLoading, login, logout])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
