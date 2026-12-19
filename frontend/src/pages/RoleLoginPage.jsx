import { useState } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { dashboardPathForRole, useAuth } from '../context/auth.js'

const roles = {
  student: { key: 'STUDENT', title: 'Student login', eyebrow: 'STUDENT PORTAL', intro: 'Sign in to explore opportunities and follow your career journey.' },
  recruiter: { key: 'RECRUITER', title: 'Recruiter login', eyebrow: 'RECRUITER PORTAL', intro: 'Sign in to manage your company’s hiring activity.' },
  admin: { key: 'ADMIN', title: 'Administrator login', eyebrow: 'ADMIN PORTAL', intro: 'Sign in to manage HireTrack and its community.' },
}

export default function RoleLoginPage({ role }) {
  const selectedRole = roles[role]
  const { user, isLoading, login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [error, setError] = useState('')
  const [fieldErrors, setFieldErrors] = useState({})
  const [isSubmitting, setIsSubmitting] = useState(false)
  const registrationNotice = location.state?.notice

  if (!selectedRole) return <Navigate to="/login" replace />
  if (isLoading) return <main className="auth-loading" role="status">Restoring your HireTrack session…</main>
  if (user) return <Navigate to={user.mustChangePassword ? '/change-password' : dashboardPathForRole(user.role)} replace />

  async function handleSubmit(event) {
    event.preventDefault()
    setError('')
    const validationErrors = {}
    const normalizedEmail = email.trim()
    if (!normalizedEmail || normalizedEmail.length > 254 || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(normalizedEmail)) {
      validationErrors.email = 'Enter a valid email address.'
    }
    if (!password) validationErrors.password = 'Enter your password.'
    if (Object.keys(validationErrors).length) {
      setFieldErrors(validationErrors)
      setError('Please correct the highlighted fields.')
      return
    }

    setFieldErrors({})
    setIsSubmitting(true)
    try {
      const signedInUser = await login({ email: normalizedEmail, password }, selectedRole.key)
      setPassword('')
      navigate(signedInUser.mustChangePassword ? '/change-password' : dashboardPathForRole(signedInUser.role), { replace: true })
    } catch (requestError) {
      setPassword('')
      setError(requestError.message || 'Sign-in failed. Please try again.')
      setFieldErrors(requestError.validationErrors || {})
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <main className="auth-page role-login-page">
      <section className="auth-panel role-login-panel">
        <Link className="brand auth-brand" to="/login"><span className="brand-mark">H</span><span>HireTrack</span></Link>
        <p className="eyebrow">{selectedRole.eyebrow}</p>
        <h1>{selectedRole.title}</h1>
        <p className="auth-intro">{selectedRole.intro}</p>
        <form className="auth-form" onSubmit={handleSubmit} noValidate aria-busy={isSubmitting}>
          {registrationNotice ? <p className="form-success" role="status">{registrationNotice}</p> : null}
          {error ? <p className="form-error" role="alert">{error}</p> : null}
          <label htmlFor="login-email">Email address</label>
          <input id="login-email" name="email" type="email" placeholder="you@example.com" autoComplete="username"
            maxLength={254} required value={email} onChange={(event) => setEmail(event.target.value)}
            aria-invalid={Boolean(fieldErrors.email)} aria-describedby={fieldErrors.email ? 'login-email-error' : undefined} />
          {fieldErrors.email ? <small className="field-error" id="login-email-error">{fieldErrors.email}</small> : null}
          <label htmlFor="login-password">Password</label>
          <div className="password-field-wrap">
            <input id="login-password" name="password" type={showPassword ? 'text' : 'password'} placeholder="Enter your password"
              autoComplete="current-password" maxLength={128} required value={password}
              onChange={(event) => setPassword(event.target.value)} aria-invalid={Boolean(fieldErrors.password)}
              aria-describedby={fieldErrors.password ? 'login-password-error' : undefined} />
            <button className="password-visibility" type="button" onClick={() => setShowPassword((visible) => !visible)}
              aria-label={showPassword ? 'Hide password' : 'Show password'} aria-pressed={showPassword}>
              {showPassword ? 'Hide' : 'Show'}
            </button>
          </div>
          {fieldErrors.password ? <small className="field-error" id="login-password-error">{fieldErrors.password}</small> : null}
          <div className="form-row forgot-row"><span>Keep your password private.</span><Link to="/forgot-password">Forgot password?</Link></div>
          <button className="button primary full-width" type="submit" disabled={isSubmitting}>
            {isSubmitting ? 'Signing in…' : 'Sign in'} <span aria-hidden="true">→</span>
          </button>
        </form>
        {role === 'student' ? <p className="auth-switch">New to HireTrack? <Link to="/register">Create a student account</Link></p> : null}
        <nav className="login-role-switch" aria-label="Switch login type">
          <span>Other login:</span>
          {Object.entries(roles).filter(([key]) => key !== role).map(([key, item]) => (
            <Link key={key} to={`/login/${key}`}>{item.title.replace(' login', '')}</Link>
          ))}
        </nav>
        <p className="auth-note">Access is based on your HireTrack account role.</p>
      </section>
      <section className="auth-art" aria-label="HireTrack introduction">
        <div className="art-orbit orbit-one" /><div className="art-orbit orbit-two" />
        <div className="art-content">
          <span className="art-tag">YOUR CAREER, IN MOTION</span>
          <h2>One clear path from campus to career.</h2>
          <p>Opportunities, applications and interviews stay connected in one workspace.</p>
          <div className="art-stat"><span className="stat-spark">✦</span><div><strong>One trusted workspace</strong><span>Designed for students and hiring teams.</span></div></div>
        </div>
      </section>
    </main>
  )
}
