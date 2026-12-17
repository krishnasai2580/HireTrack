import { useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { apiRequest } from '../services/apiClient.js'
import { dashboardPathForRole, useAuth } from '../context/auth.js'

export default function RegisterPage() {
  const { user, isLoading } = useAuth()
  const navigate = useNavigate()
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [phone, setPhone] = useState('')
  const [error, setError] = useState('')
  const [fieldErrors, setFieldErrors] = useState({})
  const [isSubmitting, setIsSubmitting] = useState(false)

  if (isLoading) return <main className="auth-loading" role="status">Restoring your HireTrack session…</main>
  if (user) return <Navigate to={dashboardPathForRole(user.role)} replace />

  async function handleSubmit(event) {
    event.preventDefault()
    setError('')
    const errors = {}
    if (!fullName.trim()) errors.fullName = 'Enter your full name.'
    else if (fullName.trim().length > 160) errors.fullName = 'Full name must be 160 characters or fewer.'
    const emailValue = email.trim()
    if (!emailValue) errors.email = 'Enter your email address.'
    else if (emailValue.length > 254 || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(emailValue)) {
      errors.email = 'Enter a valid email address (254 characters or fewer).'
    }
    if (password.length < 12 || password.length > 128) {
      errors.password = 'Password must be between 12 and 128 characters.'
    }
    if (phone.trim().length > 30) errors.phone = 'Phone must be 30 characters or fewer.'
    if (Object.keys(errors).length) {
      setFieldErrors(errors)
      setError('Please correct the highlighted fields.')
      return
    }

    setFieldErrors({})
    setIsSubmitting(true)
    try {
      await apiRequest('/auth/register', {
        method: 'POST',
        auth: false,
        body: {
          fullName: fullName.trim(),
          email: emailValue,
          password,
          phone: phone.trim() || null,
        },
      })
      setPassword('')
      navigate('/login', {
        replace: true,
        state: { notice: 'Your student account was created. Sign in to continue.' },
      })
    } catch (requestError) {
      setError(requestError.message || 'Registration failed. Please try again.')
      setFieldErrors(requestError.validationErrors || {})
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <main className="auth-page register-page">
      <section className="auth-panel">
        <Link className="brand auth-brand" to="/"><span className="brand-mark">H</span><span>HireTrack</span></Link>
        <p className="eyebrow">GET STARTED</p>
        <h1>Your next chapter starts here.</h1>
        <p className="auth-intro">Create a student account for your campus hiring journey.</p>
        <form className="auth-form" onSubmit={handleSubmit} noValidate>
          {error ? <p className="form-error" role="alert">{error}</p> : null}
          <label htmlFor="full-name">Full name</label>
          <input id="full-name" name="fullName" type="text" placeholder="Your name" autoComplete="name"
            maxLength={160} required value={fullName} onChange={(event) => setFullName(event.target.value)}
            aria-invalid={Boolean(fieldErrors.fullName)} aria-describedby={fieldErrors.fullName ? 'register-name-error' : undefined} />
          {fieldErrors.fullName ? <small className="field-error" id="register-name-error">{fieldErrors.fullName}</small> : null}
          <label htmlFor="register-email">Email address</label>
          <input id="register-email" name="email" type="email" placeholder="you@university.edu" autoComplete="email"
            maxLength={254} required value={email} onChange={(event) => setEmail(event.target.value)}
            aria-invalid={Boolean(fieldErrors.email)} aria-describedby={fieldErrors.email ? 'register-email-error' : undefined} />
          {fieldErrors.email ? <small className="field-error" id="register-email-error">{fieldErrors.email}</small> : null}
          <label htmlFor="phone">Phone <span className="optional-label">(optional)</span></label>
          <input id="phone" name="phone" type="tel" placeholder="Phone number" autoComplete="tel"
            maxLength={30} value={phone} onChange={(event) => setPhone(event.target.value)}
            aria-invalid={Boolean(fieldErrors.phone)} aria-describedby={fieldErrors.phone ? 'register-phone-error' : undefined} />
          {fieldErrors.phone ? <small className="field-error" id="register-phone-error">{fieldErrors.phone}</small> : null}
          <label htmlFor="new-password">Create password</label>
          <input id="new-password" name="password" type="password" placeholder="12–128 characters"
            minLength={12} maxLength={128} autoComplete="new-password" required value={password}
            onChange={(event) => setPassword(event.target.value)} aria-invalid={Boolean(fieldErrors.password)}
            aria-describedby={fieldErrors.password ? 'register-password-error' : 'password-guidance'} />
          {fieldErrors.password
            ? <small className="field-error" id="register-password-error">{fieldErrors.password}</small>
            : <small className="field-hint" id="password-guidance">Use between 12 and 128 characters.</small>}
          <button className="button primary full-width" type="submit" disabled={isSubmitting}>
            {isSubmitting ? 'Creating account…' : 'Create student account'} <span aria-hidden="true">→</span>
          </button>
        </form>
        <p className="auth-switch">Already have an account? <Link to="/login">Sign in</Link></p>
        <p className="auth-note">Recruiter and admin access is provisioned by HireTrack administrators.</p>
      </section>
      <section className="auth-art register-art" aria-label="HireTrack introduction">
        <div className="art-orbit orbit-one" /><div className="art-orbit orbit-two" />
        <div className="art-content">
          <span className="art-tag">A BETTER WAY TO BEGIN</span>
          <h2>Good opportunities deserve a clear process.</h2>
          <p>Keep your profile, hiring activity and next steps easy to follow.</p>
          <div className="art-stat"><span className="stat-spark">✦</span><div><strong>One shared view</strong><span>Students and hiring teams stay in sync.</span></div></div>
        </div>
      </section>
    </main>
  )
}
