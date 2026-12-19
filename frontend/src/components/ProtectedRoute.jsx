import { Navigate, useLocation } from 'react-router-dom'
import { dashboardPathForRole, useAuth } from '../context/auth.js'

export default function ProtectedRoute({ allowedRole, children }) {
  const { user, isAuthenticated, isLoading } = useAuth()
  const location = useLocation()

  if (isLoading) {
    return <main className="auth-loading" role="status" aria-live="polite">Restoring your HireTrack session…</main>
  }
  if (!isAuthenticated) return <Navigate to="/login" replace state={{ from: location.pathname }} />
  if (user.mustChangePassword && location.pathname !== '/change-password') return <Navigate to="/change-password" replace />
  if (user.role !== allowedRole) return <Navigate to={dashboardPathForRole(user.role)} replace />
  return children
}
