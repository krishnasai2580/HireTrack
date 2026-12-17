import { createContext, useContext } from 'react'

export const AuthContext = createContext(null)

export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth must be used inside AuthProvider.')
  return context
}

export function dashboardPathForRole(role) {
  return ({ STUDENT: '/student', RECRUITER: '/recruiter', ADMIN: '/admin' })[role] || '/login'
}
