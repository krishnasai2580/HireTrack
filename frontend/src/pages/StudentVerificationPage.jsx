import { useEffect, useState } from 'react'
import { apiRequest } from '../services/apiClient.js'

const CATEGORY_LABELS = { CURRENT_STUDENT: 'Current student', GRADUATE_JOB_SEEKER: 'Graduate job seeker' }
const DOCUMENTS = {
  CURRENT_STUDENT: [['COLLEGE_ID', 'College ID card']],
  GRADUATE_JOB_SEEKER: [
    ['DEGREE_CERTIFICATE', 'Degree certificate'],
    ['PROVISIONAL_CERTIFICATE', 'Provisional certificate'],
    ['FINAL_MARKSHEET', 'Final marksheet'],
  ],
}

export default function StudentVerificationPage() {
  const [state, setState] = useState(null)
  const [history, setHistory] = useState([])
  const [category, setCategory] = useState('')
  const [form, setForm] = useState({ institutionName: '', registrationNumber: '', department: '', graduationYear: '' })
  const [selectedFiles, setSelectedFiles] = useState({})
  const [otp, setOtp] = useState('')
  const [otpSent, setOtpSent] = useState(false)
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const [reload, setReload] = useState(0)

  useEffect(() => {
    let active = true
    async function loadVerification() {
      const [stateResult, historyResult] = await Promise.allSettled([
        apiRequest('/students/me/verification'), apiRequest('/students/me/verification/history'),
      ])
      if (!active) return
      const issues = []
      if (stateResult.status === 'fulfilled') {
        setState(stateResult.value)
        setCategory(stateResult.value.profileCategory || '')
        const latest = stateResult.value.latestRequest
        if (latest) setForm({ institutionName: latest.institutionName || '', registrationNumber: latest.registrationNumber || '',
          department: latest.department || '', graduationYear: latest.graduationYear ? String(latest.graduationYear) : '' })
      } else issues.push(stateResult.reason?.message || 'Verification status could not be loaded.')
      if (historyResult.status === 'fulfilled' && Array.isArray(historyResult.value)) setHistory(historyResult.value)
      else if (historyResult.status === 'rejected') issues.push(historyResult.reason?.message || 'Verification history could not be loaded.')
      setError(issues.join(' '))
      setLoading(false)
    }
    loadVerification().catch((requestError) => {
      if (active) { setError(requestError.message || 'Verification details could not be loaded.'); setLoading(false) }
    })
    return () => { active = false }
  }, [reload])

  async function saveCategory(nextCategory = category) {
    if (!nextCategory) { setError('Choose a job seeker category.'); return false }
    setBusy(true); setError(''); setMessage('')
    try {
      const result = await apiRequest('/students/me/verification/category', { method: 'PUT', body: { profileCategory: nextCategory } })
      setState(result)
      setCategory(result.profileCategory)
      setMessage(result.emailVerified
        ? 'Category saved. Your registered email is verified.'
        : 'Category saved. Verify your registered email before submitting.')
      return true
    } catch (requestError) {
      setError(requestError.message || 'Category could not be saved.')
      return false
    } finally { setBusy(false) }
  }

  async function requestOtp() {
    const saved = await saveCategory()
    if (!saved) return
    setBusy(true); setError(''); setMessage('')
    try {
      await apiRequest('/students/me/verification/email-otp', { method: 'POST' })
      setOtpSent(true)
      setMessage('A code was sent to your registered account email.')
    } catch (requestError) { setError(requestError.message || 'Email code could not be sent.') }
    finally { setBusy(false) }
  }

  async function verifyOtp(event) {
    event.preventDefault(); setBusy(true); setError(''); setMessage('')
    try {
      await apiRequest('/students/me/verification/email-otp/verify', { method: 'POST', body: { otp } })
      setOtp(''); setState((current) => current ? { ...current, emailVerified: true } : current)
      setMessage('Registered email verified. You can submit your education documents.')
    } catch (requestError) { setError(requestError.message || 'Email code was not accepted.') }
    finally { setBusy(false) }
  }

  async function submit(event) {
    event.preventDefault(); setBusy(true); setError(''); setMessage('')
    try {
      const detailsSaved = await saveCategory()
      if (!detailsSaved) return
      if (category === 'GRADUATE_JOB_SEEKER' && !Object.values(selectedFiles).some(Boolean)) {
        setError('Upload at least one degree certificate, provisional certificate, or final marksheet.')
        return
      }
      const formData = new FormData()
      formData.append('submission', new Blob([JSON.stringify({ ...form, profileCategory: category,
        graduationYear: Number(form.graduationYear) })], { type: 'application/json' }))
      Object.entries(selectedFiles).forEach(([documentType, file]) => {
        if (file) { formData.append('documentTypes', documentType); formData.append('files', file) }
      })
      await apiRequest('/students/me/verification', { method: 'POST', body: formData })
      setMessage('Verification request submitted for Admin review.')
      setSelectedFiles({})
      setLoading(true); setReload((value) => value + 1)
    } catch (requestError) { setError(requestError.message || 'Verification request could not be submitted.') }
    finally { setBusy(false) }
  }

  async function download(document) {
    setBusy(true); setError('')
    try {
      const blob = await apiRequest(`/students/me/verification/documents/${document.id}`, { responseType: 'blob' })
      const url = URL.createObjectURL(blob)
      const anchor = window.document.createElement('a'); anchor.href = url; anchor.download = document.originalFilename; anchor.click()
      window.setTimeout(() => URL.revokeObjectURL(url), 1000)
    } catch (requestError) { setError(requestError.message || 'The document could not be downloaded.') }
    finally { setBusy(false) }
  }

  const pending = state?.latestRequest?.status === 'PENDING'
  const canSubmit = Boolean(category && state?.emailVerified && !pending)

  return <>
    <header className="page-header"><div><p className="eyebrow">STUDENT VERIFICATION</p><h1>Education verification</h1>
      <p>Verify ownership of your registered email and submit education documents for Admin review.</p></div>
      <button className="button student-refresh" type="button" disabled={loading || busy} onClick={() => { setLoading(true); setReload((value) => value + 1) }}>Refresh</button>
    </header>
    {loading ? <section className="panel dashboard-state" role="status">Loading verification status…</section> : null}
    {error ? <section className="panel dashboard-state student-error" role="alert"><p>{error}</p><button className="student-secondary-button" type="button" onClick={() => { setLoading(true); setReload((value) => value + 1) }}>Retry</button></section> : null}
    {message ? <p className="student-success" role="status">{message}</p> : null}
    {!loading ? <>
      <section className="panel student-profile-page-panel">
        <h2>Choose your job seeker category</h2>
        <p className="student-muted">Changing category invalidates earlier verification for applications. Verify your email after choosing.</p>
        <label>Category<select value={category} disabled={busy} onChange={(event) => {
          const next = event.target.value; const changed = next !== category
          setCategory(next); setSelectedFiles({})
          if (changed) setState((current) => current ? { ...current, emailVerified: false } : current)
          if (next) saveCategory(next)
        }}>
          <option value="">Select category</option><option value="CURRENT_STUDENT">Current student</option><option value="GRADUATE_JOB_SEEKER">Graduate job seeker</option>
        </select></label>
        {state?.latestRequest ? <p>Status: <strong>{state.latestRequest.status === 'VERIFIED' && !state.verifiedForCurrentCategory
          ? 'VERIFICATION INVALIDATED · NEW SUBMISSION REQUIRED' : state.latestRequest.status.replaceAll('_', ' ')}</strong>
          {state.latestRequest.reviewReason ? ` · ${state.latestRequest.reviewReason}` : ''}</p> : <p className="student-muted">No verification request submitted.</p>}
      </section>
      <section className="panel student-profile-page-panel">
        <h2>Registered email verification</h2>
        <p>{state?.emailVerified ? 'Your registered account email is verified.' : 'Your registered account email has not been verified.'}</p>
        {!state?.emailVerified ? <div className="verification-otp-actions">
          <button className="button primary" type="button" disabled={busy || !category} onClick={requestOtp}>{busy ? 'Working…' : 'Send code to registered email'}</button>
          {otpSent ? <form onSubmit={verifyOtp}><label>Six-digit code<input inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]{6}" maxLength="6" required value={otp} onChange={(event) => setOtp(event.target.value)} /></label>
            <button className="student-secondary-button" type="submit" disabled={busy}>Verify code</button></form> : null}
        </div> : null}
      </section>
      {category ? <section className="panel student-profile-page-panel">
        <h2>Education details and documents</h2>
        <p className="student-muted">{category === 'CURRENT_STUDENT' ? 'A college ID is required.' : 'Submit at least one degree certificate, provisional certificate, or final marksheet. No bonafide certificate is required.'}</p>
        <form className="student-profile-form" onSubmit={submit}>
          <label>College / university<input required maxLength="200" value={form.institutionName} onChange={(event) => setForm({ ...form, institutionName: event.target.value })} /></label>
          <label>Registration number<input required maxLength="64" value={form.registrationNumber} onChange={(event) => setForm({ ...form, registrationNumber: event.target.value })} /></label>
          <label>Department<input required maxLength="120" value={form.department} onChange={(event) => setForm({ ...form, department: event.target.value })} /></label>
          <label>Graduation year<input type="number" required min="1" max="9999" value={form.graduationYear} onChange={(event) => setForm({ ...form, graduationYear: event.target.value })} /></label>
          {DOCUMENTS[category].map(([type, label]) => <label key={type}>{label}{category === 'GRADUATE_JOB_SEEKER' ? ' (select one or more)' : ''}
            <input type="file" accept="application/pdf,image/jpeg,image/png" required={category === 'CURRENT_STUDENT'} disabled={busy}
              onChange={(event) => setSelectedFiles((current) => ({ ...current, [type]: event.target.files?.[0] || null }))} /></label>)}
          {!canSubmit ? <p className="student-muted">Verify your registered email before submitting. Only one request may be pending at a time.</p> : null}
          <button className="button primary" type="submit" disabled={busy || !canSubmit}>{busy ? 'Submitting…' : 'Submit for verification'}</button>
        </form>
      </section> : null}
      <section className="panel student-profile-page-panel"><h2>Verification history</h2>
        {history.length ? <div className="student-application-list">{history.map((item) => <article key={item.requestId} className="student-application-card">
          <div><strong>{CATEGORY_LABELS[item.profileCategory]}</strong><span>{item.institutionName} · Submitted {item.submittedAt ? new Date(item.submittedAt).toLocaleString() : '—'}</span>
            <span>Status: {item.status.replaceAll('_', ' ')}{item.reviewedAt ? ` · Reviewed ${new Date(item.reviewedAt).toLocaleString()}` : ''}</span>
            {item.reviewReason ? <span>Review note: {item.reviewReason}</span> : null}
          </div><ul>{item.documents.map((doc) => <li key={doc.id}>{doc.documentType.replaceAll('_', ' ')} · {doc.originalFilename}
            <button className="student-secondary-button" type="button" disabled={busy} onClick={() => download(doc)}>Download</button></li>)}</ul>
        </article>)}</div> : <p className="student-muted">No verification history yet.</p>}
      </section>
    </> : null}
  </>
}
