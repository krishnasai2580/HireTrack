import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/auth.js'
import { apiRequest } from '../services/apiClient.js'

export default function ChangeTemporaryPasswordPage() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const [password, setPassword] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function submit(event) {
    event.preventDefault()
    setError('')
    if (password.length < 12 || password.length > 128) { setError('Use a password between 12 and 128 characters.'); return }
    if (password !== confirmation) { setError('The passwords do not match.'); return }
    setBusy(true)
    try {
      await apiRequest('/auth/password/change', { method: 'POST', body: { newPassword: password } })
      setPassword(''); setConfirmation('')
      logout()
      navigate(`/login/${user.role.toLowerCase()}`, { replace: true, state: { notice: 'Password updated. Sign in with your new password.' } })
    } catch (requestError) {
      setPassword(''); setConfirmation('')
      setError(requestError.message || 'The password could not be changed. Sign in again and retry.')
    } finally { setBusy(false) }
  }

  return <main className="auth-page login-choice-page">
    <section className="auth-panel forgot-placeholder-panel">
      <Link className="brand auth-brand" to="/login"><span className="brand-mark">H</span><span>HireTrack</span></Link>
      <p className="eyebrow">ACCOUNT SECURITY</p><h1>Choose a new password</h1>
      <p className="auth-intro">Your temporary password only allows this change. Choose a new password now to continue.</p>
      <form className="auth-form" onSubmit={submit} noValidate aria-busy={busy}>
        {error ? <p className="form-error" role="alert">{error}</p> : null}
        <label htmlFor="new-password">New password</label>
        <input id="new-password" type="password" autoComplete="new-password" minLength={12} maxLength={128} required value={password} onChange={(event) => setPassword(event.target.value)} />
        <label htmlFor="confirm-password">Confirm new password</label>
        <input id="confirm-password" type="password" autoComplete="new-password" minLength={12} maxLength={128} required value={confirmation} onChange={(event) => setConfirmation(event.target.value)} />
        <button className="button primary full-width" type="submit" disabled={busy}>{busy ? 'Updating…' : 'Update password'}</button>
      </form>
    </section>
    <section className="auth-art" aria-label="HireTrack account security"><div className="art-content"><span className="art-tag">SECURE ACCOUNT RECOVERY</span><h2>One quick step to continue.</h2><p>Your temporary credential expires after 15 minutes and cannot be reused after this change.</p></div></section>
  </main>
}
