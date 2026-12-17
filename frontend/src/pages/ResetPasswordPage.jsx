import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { apiRequest } from '../services/apiClient.js'
import { passwordResetTokenFromHash } from '../utils/passwordResetRouting.js'

export default function ResetPasswordPage() {
  const location = useLocation()
  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState(false)
  const [token] = useState(() => passwordResetTokenFromHash(window.location.hash))

  async function submit(event) {
    event.preventDefault()
    setError('')
    if (password.length < 12 || password.length > 128) { setError('Password must be 12–128 characters.'); return }
    if (password !== confirm) { setError('The passwords do not match.'); return }
    if (!token) { setError('This reset link is invalid or has expired. Request a new link.'); return }
    setBusy(true)
    try {
      await apiRequest('/auth/password-reset/complete', { method: 'POST', auth: false, body: { token, newPassword: password } })
      setPassword(''); setConfirm(''); setSuccess(true)
      window.history.replaceState({}, document.title, `${location.pathname}`)
    } catch (requestError) {
      setPassword(''); setConfirm('')
      setError(requestError.status === 409 ? 'This reset link has expired. Request a new one.'
        : requestError.status === 400 ? 'This reset link is invalid or has already been used.'
          : requestError.message || 'The password could not be reset. Please try again.')
    } finally { setBusy(false) }
  }

  return <main className="auth-page login-choice-page">
    <section className="auth-panel forgot-placeholder-panel">
      <Link className="brand auth-brand" to="/login"><span className="brand-mark">H</span><span>HireTrack</span></Link>
      <p className="eyebrow">ACCOUNT SECURITY</p><h1>Choose a new password</h1>
      {success ? <><p className="form-success" role="status">Your password has been updated. Sign in with your new password.</p><Link className="button primary full-width" to="/login">Continue to login</Link></> : <form className="auth-form" onSubmit={submit} noValidate aria-busy={busy}>
        <p className="auth-intro">Use a password between 12 and 128 characters.</p>
        {error ? <p className="form-error" role="alert">{error}</p> : null}
        <label htmlFor="new-password">New password</label>
        <input id="new-password" type="password" autoComplete="new-password" minLength={12} maxLength={128} required value={password} onChange={(event) => setPassword(event.target.value)} />
        <label htmlFor="confirm-password">Confirm new password</label>
        <input id="confirm-password" type="password" autoComplete="new-password" minLength={12} maxLength={128} required value={confirm} onChange={(event) => setConfirm(event.target.value)} />
        <button className="button primary full-width" type="submit" disabled={busy}>{busy ? 'Updating…' : 'Update password'}</button>
      </form>}
      <p className="auth-switch"><Link to="/forgot-password">Request another reset link</Link></p>
      <Link className="button student-secondary-button full-width forgot-back-link" to="/login">Back to login options</Link>
    </section>
    <section className="auth-art" aria-label="HireTrack account recovery"><div className="art-content"><span className="art-tag">SECURE RESET</span><h2>A fresh start for your account.</h2><p>Reset links are private, temporary and single-use.</p></div></section>
  </main>
}
