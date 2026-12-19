import { useState } from 'react'
import { Link } from 'react-router-dom'
import { apiRequest } from '../services/apiClient.js'

export default function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [sent, setSent] = useState(false)

  async function submit(event) {
    event.preventDefault()
    setError('')
    const normalized = email.trim()
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(normalized) || normalized.length > 254) {
      setError('Enter a valid email address.')
      return
    }
    setBusy(true)
    try {
      await apiRequest('/auth/password-reset/request', { method: 'POST', auth: false, body: { email: normalized } })
      setSent(true)
    } catch (requestError) {
      setError(requestError.message || 'We could not process that request. Please try again later.')
    } finally { setBusy(false) }
  }

  return <main className="auth-page login-choice-page">
    <section className="auth-panel forgot-placeholder-panel">
      <Link className="brand auth-brand" to="/login"><span className="brand-mark">H</span><span>HireTrack</span></Link>
      <p className="eyebrow">ACCOUNT HELP</p><h1>Reset your password</h1>
      <p className="auth-intro">Enter your account email. A request will be sent to the placement team for review.</p>
      {sent ? <p className="form-success" role="status">If an account matches that email, the request will be reviewed. If approved, a temporary password will be sent to the registered email.</p> : <form className="auth-form" onSubmit={submit} noValidate aria-busy={busy}>
        {error ? <p className="form-error" role="alert">{error}</p> : null}
        <label htmlFor="reset-email">Email address</label>
        <input id="reset-email" type="email" autoComplete="email" maxLength={254} required value={email}
          onChange={(event) => setEmail(event.target.value)} aria-invalid={Boolean(error)} />
        <button className="button primary full-width" type="submit" disabled={busy}>{busy ? 'Submitting…' : 'Submit request'}</button>
      </form>}
      <p className="auth-switch"><Link to="/login/student">Student login</Link> · <Link to="/login/recruiter">Recruiter login</Link> · <Link to="/login/admin">Admin login</Link></p>
      <Link className="button student-secondary-button full-width forgot-back-link" to="/login">Back to login options</Link>
    </section>
      <section className="auth-art" aria-label="HireTrack account recovery"><div className="art-content"><span className="art-tag">ACCOUNT SECURITY</span><h2>Get back to your next step.</h2><p>Requests are reviewed by an administrator. Approved temporary passwords expire after 15 minutes and require an immediate password change.</p></div></section>
  </main>
}
