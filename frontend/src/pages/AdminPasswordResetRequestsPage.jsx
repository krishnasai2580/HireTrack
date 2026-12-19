import { useEffect, useState } from 'react'
import PageHeader from '../components/PageHeader.jsx'
import { apiRequest } from '../services/apiClient.js'

const PAGE_SIZE = 20

export default function AdminPasswordResetRequestsPage() {
  const [view, setView] = useState('pending')
  const [page, setPage] = useState(null)
  const [notifications, setNotifications] = useState([])
  const [selected, setSelected] = useState(null)
  const [reason, setReason] = useState('')
  const [manualPassword, setManualPassword] = useState('')
  const [generatedPassword, setGeneratedPassword] = useState('')
  const [pageNumber, setPageNumber] = useState(0)
  const [busy, setBusy] = useState(false)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const [reload, setReload] = useState(0)

  useEffect(() => {
    let active = true
    Promise.all([
      apiRequest(`/admin/password-reset-requests/${view}?page=${pageNumber}&size=${PAGE_SIZE}`),
      apiRequest('/notifications/me'),
    ]).then(([result, notes]) => {
      if (!active) return
      setPage(result)
      setNotifications(Array.isArray(notes) ? notes.filter((item) => item.title === 'Password reset request').slice(0, 8) : [])
      setError('')
    }).catch((requestError) => {
      if (active) setError(requestError.message || 'Password reset requests could not be loaded.')
    }).finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [view, pageNumber, reload])

  async function generatePassword() {
    if (!selected || selected.status !== 'PENDING') return
    setBusy(true); setError(''); setMessage(''); setGeneratedPassword(''); setManualPassword('')
    try {
      const result = await apiRequest('/admin/password-reset-requests/temporary-password/generate', { method: 'POST' })
      if (typeof result?.temporaryPassword !== 'string' || result.temporaryPassword.length < 12) throw new Error('A temporary password could not be generated.')
      setGeneratedPassword(result.temporaryPassword)
      setMessage('Temporary password generated. Send it to the registered email to approve this request.')
    } catch (requestError) { setError(requestError.message || 'A temporary password could not be generated.') }
    finally { setBusy(false) }
  }

  async function sendPassword() {
    if (!selected || selected.status !== 'PENDING') return
    const credential = generatedPassword || manualPassword
    if (credential.length < 12 || credential.length > 128) { setError('Temporary passwords must be 12 to 128 characters.'); return }
    if (!window.confirm(`Send a temporary password to ${selected.email}, the account's registered email?`)) return
    setBusy(true); setError(''); setMessage('')
    try {
      const updated = await apiRequest(`/admin/password-reset-requests/${selected.id}/temporary-password`, {
        method: 'POST', body: { temporaryPassword: credential },
      })
      setSelected(updated); setGeneratedPassword(''); setManualPassword(''); setReason('')
      setMessage('Temporary password was sent to the registered email. The user must change it within 15 minutes.')
      setReload((value) => value + 1)
    } catch (requestError) { setError(requestError.message || 'The temporary password could not be sent.') }
    finally { setBusy(false) }
  }

  async function copyGeneratedPassword() {
    try { await navigator.clipboard.writeText(generatedPassword); setMessage('Temporary password copied. Send it to the registered email to approve the request.') }
    catch { setError('Clipboard access is unavailable. You can select and copy the password manually.') }
  }

  async function rejectRequest() {
    if (!selected) return
    if (!reason.trim()) { setError('Enter a reason before rejecting this request.'); return }
    if (!window.confirm(`Reject the reset request for ${selected.email}?`)) return
    setBusy(true); setError(''); setMessage('')
    try {
      const updated = await apiRequest(`/admin/password-reset-requests/${selected.id}/decision`, {
        method: 'PATCH', body: { decision: 'REJECT', reason: reason.trim() },
      })
      setSelected(updated); setGeneratedPassword(''); setManualPassword(''); setReason('')
      setMessage('Request rejected.')
      setReload((value) => value + 1)
    } catch (requestError) { setError(requestError.message || 'The request could not be rejected.') }
    finally { setBusy(false) }
  }

  function changeView(next) {
    setView(next); setPageNumber(0); setPage(null); setSelected(null); setGeneratedPassword(''); setManualPassword(''); setError(''); setMessage(''); setLoading(true)
  }

  return <>
    <PageHeader eyebrow="ADMIN REVIEW" title="Password reset requests"
      description="Review account recovery requests. A temporary password is sent only to the user's registered email and expires after 15 minutes."
      action={<button className="button student-refresh" type="button" disabled={loading || busy}
        onClick={() => { setLoading(true); setReload((value) => value + 1) }}>Refresh</button>} />
    {error ? <section className="panel dashboard-state student-error" role="alert"><p>{error}</p>
      <button className="student-secondary-button" type="button" onClick={() => { setLoading(true); setReload((value) => value + 1) }}>Retry</button></section> : null}
    {message ? <p className="student-success" role="status">{message}</p> : null}
    <div className="student-content-grid admin-verification-grid">
      <section className="panel student-panel">
        <div className="student-panel-heading"><div><p className="eyebrow">REQUEST QUEUE</p><h2>{view === 'pending' ? 'Pending' : 'History'}</h2></div><span>{page?.totalElements ?? 0}</span></div>
        <div className="admin-row-actions" role="group" aria-label="Request view">
          <button className="student-secondary-button" type="button" aria-pressed={view === 'pending'} disabled={busy} onClick={() => changeView('pending')}>Pending</button>
          <button className="student-secondary-button" type="button" aria-pressed={view === 'history'} disabled={busy} onClick={() => changeView('history')}>History</button>
        </div>
        {loading ? <p role="status">Loading requests…</p> : page?.content?.length ? <ul className="student-simple-list">
          {page.content.map((item) => <li key={item.id}>
            <strong>{item.fullName} · {item.email}</strong>
            <span>{item.role} · {item.status.replaceAll('_', ' ')} · {item.requestedAt ? new Date(item.requestedAt).toLocaleString() : 'Time unavailable'}</span>
            <button className="student-secondary-button" type="button" disabled={busy} aria-pressed={selected?.id === item.id}
              onClick={() => { setSelected(item); setReason(''); setManualPassword(''); setGeneratedPassword(''); setError(''); setMessage('') }}>View request</button>
          </li>)}</ul> : <p className="student-muted">{view === 'pending' ? 'There are no pending reset requests.' : 'No request history is available.'}</p>}
        {page ? <div className="admin-pagination"><button className="student-secondary-button" type="button" disabled={page.first || loading}
          onClick={() => { setLoading(true); setPageNumber((value) => value - 1) }}>Previous</button>
          <span>Page {page.totalPages ? page.page + 1 : 0} of {Math.max(page.totalPages, 1)}</span>
          <button className="student-secondary-button" type="button" disabled={page.last || loading}
            onClick={() => { setLoading(true); setPageNumber((value) => value + 1) }}>Next</button></div> : null}
      </section>
      <section className="panel student-panel">
        <div className="student-panel-heading"><div><p className="eyebrow">REQUEST DETAILS</p><h2>{selected ? `Request ${selected.id}` : 'Select a request'}</h2></div></div>
        {selected ? <>
          <dl className="student-profile-details">
            <div><dt>Account holder</dt><dd>{selected.fullName}</dd></div><div><dt>Registered email</dt><dd>{selected.email}</dd></div>
            <div><dt>Role / account status</dt><dd>{selected.role} / {selected.accountStatus}</dd></div><div><dt>Status</dt><dd>{selected.status.replaceAll('_', ' ')}</dd></div>
            <div><dt>Requested</dt><dd>{selected.requestedAt ? new Date(selected.requestedAt).toLocaleString() : 'Not available'}</dd></div>
            {selected.reviewedAt ? <div><dt>Reviewed</dt><dd>{new Date(selected.reviewedAt).toLocaleString()} · Admin {selected.reviewerId}</dd></div> : null}
            {selected.reviewReason ? <div><dt>Decision reason</dt><dd>{selected.reviewReason}</dd></div> : null}
            {selected.completedAt ? <div><dt>Completed</dt><dd>{new Date(selected.completedAt).toLocaleString()}</dd></div> : null}
          </dl>
          {selected.status === 'PENDING' ? <div className="student-profile-form">
            <div className="admin-row-actions"><button className="admin-action-button verify-action" type="button" disabled={busy} onClick={generatePassword}>{busy ? 'Processing…' : 'Generate temporary password'}</button></div>
            {generatedPassword ? <>
              <label htmlFor="generated-temporary-password">Generated password (shown once)</label>
              <input id="generated-temporary-password" type="text" readOnly value={generatedPassword} autoComplete="off" />
              <div className="admin-row-actions"><button className="student-secondary-button" type="button" disabled={busy} onClick={copyGeneratedPassword}>Copy</button>
                <button className="admin-action-button verify-action" type="button" disabled={busy} onClick={sendPassword}>Send generated password</button></div>
            </> : null}
            <label htmlFor="manual-temporary-password">Or enter a temporary password (12–128 characters)<input id="manual-temporary-password" type="password" autoComplete="new-password" minLength={12} maxLength={128} disabled={Boolean(generatedPassword)} value={manualPassword} onChange={(event) => setManualPassword(event.target.value)} /></label>
            <button className="admin-action-button verify-action" type="button" disabled={busy || manualPassword.length < 12 || Boolean(generatedPassword)} onClick={sendPassword}>Send manual password</button>
            <label>Rejection reason (required to reject)<textarea maxLength="1000" rows="3" value={reason} onChange={(event) => setReason(event.target.value)} /></label>
            <button className="admin-action-button reject-action" type="button" disabled={busy || !reason.trim()} onClick={rejectRequest}>Reject request</button>
          </div> : <p className="student-muted">This request has already been reviewed.</p>}
        </> : <p className="student-muted">Select a request to review its account and decision history.</p>}
      </section>
      <section className="panel student-panel"><div className="student-panel-heading"><div><p className="eyebrow">ADMIN NOTIFICATIONS</p><h2>New requests</h2></div></div>
        {notifications.length ? <ul className="student-simple-list">{notifications.map((item) => <li key={item.id}><strong>{item.title}</strong><span>{item.message}</span><small>{new Date(item.createdAt).toLocaleString()}</small></li>)}</ul> : <p className="student-muted">No password reset notifications.</p>}
      </section>
    </div>
  </>
}
