import { Link, NavLink, useLocation, useNavigate } from 'react-router-dom'
import { dashboardPathForRole, useAuth } from '../context/auth.js'

const roleLabels = { STUDENT: 'Student workspace', RECRUITER: 'Recruiter workspace', ADMIN: 'Placement office' }
const roleLinks = {
  STUDENT: [
    { to: '/student', label: 'Dashboard', icon: 'S', end: true },
    { to: '/student/profile', label: 'Profile', icon: 'P' },
    { to: '/student/verification', label: 'Education verification', icon: 'V' },
  ],
  RECRUITER: [{ to: '/recruiter', label: 'Dashboard', icon: 'R' }],
  ADMIN: [
    { to: '/admin', label: 'Dashboard', icon: 'A', end: true },
    { to: '/admin/students', label: 'Students', icon: 'S' },
    { to: '/admin/recruiters', label: 'Recruiters', icon: 'R' },
    { to: '/admin/companies', label: 'Companies', icon: 'C' },
    { to: '/admin/jobs', label: 'Jobs', icon: 'J' },
    { to: '/admin/applications', label: 'Applications', icon: 'A' },
    { to: '/admin/student-verifications', label: 'Student verification', icon: 'V' },
    { to: '/admin/password-reset-requests', label: 'Password reset requests', icon: 'P' },
  ],
}

export default function AppLayout({ children }) {
  const location = useLocation()
  const navigate = useNavigate()
  const { user, logout } = useAuth()
  const homePath = dashboardPathForRole(user.role)
  const links = roleLinks[user.role] ?? []
  const activeLabel = links.find((link) => link.to === location.pathname)?.label ?? roleLabels[user.role] ?? 'Dashboard'
  const initials = user.fullName?.split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part[0]).join('').toUpperCase() || 'U'

  function handleLogout() {
    logout()
    navigate('/login', { replace: true })
  }

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <Link className="brand" to={homePath} aria-label="HireTrack home">
          <span className="brand-mark">H</span><span>HireTrack</span>
        </Link>
        <div className="sidebar-label">WORKSPACE</div>
        <nav className="side-nav" aria-label="Main navigation">
          {links.map((link) => (
            <NavLink end={link.end} className={({ isActive }) => 'side-link' + (isActive ? ' active' : '')}
              key={link.to} to={link.to} title={link.label}>
              <span className="nav-icon">{link.icon}</span>{link.label}
            </NavLink>
          ))}
        </nav>
        <div className="sidebar-bottom">
          <div className="help-card"><span className="help-dot" /><div><strong>Need a hand?</strong><span>Your placement team is here.</span></div></div>
          <button className="side-link sign-out logout-button" type="button" onClick={handleLogout}>
            <span className="nav-icon">↗</span>Sign out
          </button>
        </div>
      </aside>
      <div className="main-column">
        <header className="topbar">
          <div className="mobile-brand"><span className="brand-mark">H</span> HireTrack</div>
          <div className="breadcrumb">Workspace <span>/</span> {activeLabel}</div>
          <div className="topbar-actions">
            <button className="icon-button" type="button" aria-label="Notifications">♧<span className="notification-dot" /></button>
          <div className="avatar" aria-label={`Signed in as ${user.fullName}`} title={user.fullName}>{initials}</div>
            <button className="topbar-logout" type="button" onClick={handleLogout}>Sign out</button>
          </div>
        </header>
        <main className="page-content">{children}</main>
        <footer className="footer"><span>HireTrack</span><span>Campus careers, made clearer.</span></footer>
      </div>
    </div>
  )
}
