import { useEffect } from 'react'
import { useNavigate } from 'react-router-dom'

/** Retires legacy reset links and removes any old token fragment from the address bar. */
export default function ResetPasswordPage() {
  const navigate = useNavigate()
  const notice = 'Reset links are no longer used. Submit a password reset request for Admin review.'
  useEffect(() => {
    window.history.replaceState({}, document.title, '/forgot-password')
    navigate('/forgot-password', { replace: true, state: { notice } })
  }, [navigate])
  return <main className="auth-loading" role="status">Opening the current password reset request page…</main>
}
