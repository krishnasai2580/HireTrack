import { Link, Navigate, useLocation } from 'react-router-dom'
import { dashboardPathForRole, useAuth } from '../context/auth.js'
import ComingSoonFeatures from '../components/ComingSoonFeatures.jsx'

const loginTypes = [
  { role: 'student', title: 'Student', description: 'Explore opportunities and track your applications.', icon: 'S' },
  { role: 'recruiter', title: 'Recruiter', description: 'Manage roles, applicants and interviews.', icon: 'R' },
  { role: 'admin', title: 'Administrator', description: 'Oversee HireTrack and manage platform activity.', icon: 'A' },
]

export default function LoginPage() {
  const { user, isLoading } = useAuth()
  const location = useLocation()
  if (isLoading) return <main className="auth-loading" role="status">Restoring your HireTrack session…</main>
  if (user) return <Navigate to={dashboardPathForRole(user.role)} replace />

  return (
    <main className="auth-page login-choice-page">
      <section className="auth-panel login-choice-panel">
        <Link className="brand auth-brand" to="/"><span className="brand-mark">H</span><span>HireTrack</span></Link>
        <p className="eyebrow">WELCOME BACK</p>
        <h1>Choose your sign-in.</h1>
        <p className="auth-intro">Select the account type you use to access HireTrack.</p>
        {location.state?.notice ? <p className="form-success" role="status">{location.state.notice}</p> : null}
        <nav className="login-type-list" aria-label="Choose a login type">
          {loginTypes.map((item) => (
            <Link className="login-type-card" key={item.role} to={`/login/${item.role}`}>
              <span className={`login-type-icon ${item.role}`} aria-hidden="true">{item.icon}</span>
              <span className="login-type-copy"><strong>{item.title}</strong><span>{item.description}</span></span>
              <span className="login-type-arrow" aria-hidden="true">→</span>
            </Link>
          ))}
        </nav>
        <p className="auth-switch">New to HireTrack? <Link to="/register">Create a student account</Link></p>
        <p className="auth-note">Recruiter and administrator access is provisioned by HireTrack administrators.</p>
        <ComingSoonFeatures compact />
      </section>
      <section className="auth-art" aria-label="HireTrack introduction">
        <div className="art-orbit orbit-one" /><div className="art-orbit orbit-two" />
        <div className="art-content">
          <span className="art-tag">YOUR CAREER, IN MOTION</span>
          <h2>One clear path from campus to career.</h2>
          <p>Bring opportunities, applications and interviews together in one thoughtful workspace.</p>
          <div className="art-stat"><span className="stat-spark">✦</span><div><strong>Built around your next step</strong><span>Designed for students, recruiters and placement teams.</span></div></div>
        </div>
      </section>
    </main>
  )
}
