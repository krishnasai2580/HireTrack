import { Navigate, Route, Routes, useLocation } from 'react-router-dom'
import AppLayout from './components/AppLayout.jsx'
import ProtectedRoute from './components/ProtectedRoute.jsx'
import { dashboardPathForRole, useAuth } from './context/auth.js'
import LoginPage from './pages/LoginPage.jsx'
import RoleLoginPage from './pages/RoleLoginPage.jsx'
import ForgotPasswordPage from './pages/ForgotPasswordPage.jsx'
import ResetPasswordPage from './pages/ResetPasswordPage.jsx'
import ChangeTemporaryPasswordPage from './pages/ChangeTemporaryPasswordPage.jsx'
import RegisterPage from './pages/RegisterPage.jsx'
import StudentProfilePage from './pages/StudentProfilePage.jsx'
import StudentVerificationPage from './pages/StudentVerificationPage.jsx'
import AdminStudentVerificationPage from './pages/AdminStudentVerificationPage.jsx'
import AdminPasswordResetRequestsPage from './pages/AdminPasswordResetRequestsPage.jsx'
import AdminManagementPage from './pages/AdminManagementPages.jsx'
import {
  AdminDashboard,
  RecruiterDashboard,
  StudentDashboard,
} from './pages/DashboardPages.jsx'
import { isPasswordResetEntry } from './utils/passwordResetRouting.js'

function HomeRedirect() {
  const { user, isAuthenticated, isLoading } = useAuth()
  if (isLoading) return <main className="auth-loading" role="status">Restoring your HireTrack session…</main>
  return <Navigate to={isAuthenticated ? (user.mustChangePassword ? '/change-password' : dashboardPathForRole(user.role)) : '/login'} replace />
}

function PasswordChangeRoute() {
  const { user, isAuthenticated, isLoading } = useAuth()
  if (isLoading) return <main className="auth-loading" role="status">Restoring your HireTrack session…</main>
  if (!isAuthenticated) return <Navigate to="/login" replace />
  if (!user.mustChangePassword) return <Navigate to={dashboardPathForRole(user.role)} replace />
  return <ChangeTemporaryPasswordPage />
}

function RootRoute() {
  const location = useLocation()
  return isPasswordResetEntry(location.pathname, location.search)
    ? <ResetPasswordPage />
    : <HomeRedirect />
}

function DashboardRoute({ role, children }) {
  return <ProtectedRoute allowedRole={role}><AppLayout>{children}</AppLayout></ProtectedRoute>
}

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<RootRoute />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/login/student" element={<RoleLoginPage role="student" />} />
      <Route path="/login/recruiter" element={<RoleLoginPage role="recruiter" />} />
      <Route path="/login/admin" element={<RoleLoginPage role="admin" />} />
      <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      <Route path="/reset-password" element={<ResetPasswordPage />} />
      <Route path="/change-password" element={<PasswordChangeRoute />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/student" element={<DashboardRoute role="STUDENT"><StudentDashboard /></DashboardRoute>} />
      <Route path="/student/profile" element={<DashboardRoute role="STUDENT"><StudentProfilePage /></DashboardRoute>} />
      <Route path="/student/verification" element={<DashboardRoute role="STUDENT"><StudentVerificationPage /></DashboardRoute>} />
      <Route path="/recruiter" element={<DashboardRoute role="RECRUITER"><RecruiterDashboard /></DashboardRoute>} />
      <Route path="/admin" element={<DashboardRoute role="ADMIN"><AdminDashboard /></DashboardRoute>} />
      <Route path="/admin/students" element={<DashboardRoute role="ADMIN"><AdminManagementPage key="students" resource="students" /></DashboardRoute>} />
      <Route path="/admin/recruiters" element={<DashboardRoute role="ADMIN"><AdminManagementPage key="recruiters" resource="recruiters" /></DashboardRoute>} />
      <Route path="/admin/companies" element={<DashboardRoute role="ADMIN"><AdminManagementPage key="companies" resource="companies" /></DashboardRoute>} />
      <Route path="/admin/jobs" element={<DashboardRoute role="ADMIN"><AdminManagementPage key="jobs" resource="jobs" /></DashboardRoute>} />
      <Route path="/admin/applications" element={<DashboardRoute role="ADMIN"><AdminManagementPage key="applications" resource="applications" /></DashboardRoute>} />
      <Route path="/admin/student-verifications" element={<DashboardRoute role="ADMIN"><AdminStudentVerificationPage /></DashboardRoute>} />
      <Route path="/admin/password-reset-requests" element={<DashboardRoute role="ADMIN"><AdminPasswordResetRequestsPage /></DashboardRoute>} />
      <Route path="*" element={<HomeRedirect />} />
    </Routes>
  )
}
