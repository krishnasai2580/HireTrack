const RESET_QUERY_MARKER = 'reset-password'

export function isPasswordResetEntry(pathname, search) {
  if (pathname === '/reset-password' || pathname === '/reset-password/') return true
  return pathname === '/' && new URLSearchParams(search).has(RESET_QUERY_MARKER)
}
