import { useEffect, useState } from 'react'
import { apiRequest } from '../services/apiClient.js'

export default function AdminStudentVerificationPage() {
  const [page, setPage] = useState(null)
  const [selected, setSelected] = useState(null)
  const [decision, setDecision] = useState('')
  const [reason, setReason] = useState('')
  const [pageNumber, setPageNumber] = useState(0)
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const [reload, setReload] = useState(0)

  useEffect(() => {
    let active = true
    async function load() {
      try {
        const result = await apiRequest(`/admin/student-verifications?page=${pageNumber}&size=20&sort=submittedAt,asc`)
        if (!active) return
        setPage(result)
        if (active) setError('')
      } catch (requestError) { if (active) setError(requestError.message || 'Student verification requests could not be loaded.') }
      finally { if (active) setLoading(false) }
    }
    load()
    return () => { active = false }
  }, [pageNumber, reload])

  async function showDetail(requestId) {
    setBusy(true); setError(''); setMessage('')
    try { setSelected(await apiRequest(`/admin/student-verifications/${requestId}`)); setDecision(''); setReason('') }
    catch (requestError) { setError(requestError.message || 'Verification details could not be loaded.') }
    finally { setBusy(false) }
  }

  async function download(document) {
    if (!selected) return
    setBusy(true); setError('')
    try {
      const blob = await apiRequest(`/admin/student-verifications/${selected.requestId}/documents/${document.id}`, { responseType: 'blob' })
      const url = URL.createObjectURL(blob)
      const anchor = window.document.createElement('a'); anchor.href = url; anchor.download = document.originalFilename; anchor.click()
      window.setTimeout(() => URL.revokeObjectURL(url), 1000)
    } catch (requestError) { setError(requestError.message || 'The document could not be downloaded.') }
    finally { setBusy(false) }
  }

  async function review(event) {
    event.preventDefault()
    if (!selected || !decision) return
    if (decision !== 'VERIFIED' && !reason.trim()) { setError('A reason is required for rejection or resubmission.'); return }
    if (!window.confirm(`Set this verification request to ${decision.replaceAll('_', ' ').toLowerCase()}?`)) return
    setBusy(true); setError(''); setMessage('')
    try {
      const updated = await apiRequest(`/admin/student-verifications/${selected.requestId}/decision`, {
        method: 'PATCH', body: { status: decision, reason: reason.trim() || null },
      })
      setSelected(updated)
      setMessage(`Request ${updated.requestId} was reviewed.`)
      setReload((value) => value + 1)
    } catch (requestError) { setError(requestError.message || 'The verification decision could not be saved.') }
    finally { setBusy(false) }
  }

  return <>
    <header className="page-header"><div><p className="eyebrow">ADMIN REVIEW</p><h1>Student verification</h1>
      <p>Review submitted education details and private documents. Decisions are recorded with reviewer and time.</p></div>
      <button className="button student-refresh" type="button" disabled={loading || busy} onClick={() => { setLoading(true); setReload((value) => value + 1) }}>Refresh</button>
    </header>
    {error ? <section className="panel dashboard-state student-error" role="alert"><p>{error}</p><button className="student-secondary-button" type="button" onClick={() => { setLoading(true); setReload((value) => value + 1) }}>Retry</button></section> : null}
    {message ? <p className="student-success" role="status">{message}</p> : null}
    <section className="student-content-grid admin-verification-grid">
      <article className="panel student-panel"><div className="student-panel-heading"><div><p className="eyebrow">PENDING QUEUE</p><h2>Requests</h2></div><span>{page?.totalElements ?? 0}</span></div>
        {loading ? <p role="status">Loading requests…</p> : page?.content?.length ? <ul className="student-simple-list">{page.content.map((item) => <li key={item.requestId}>
          <strong>{item.studentName} · {item.institutionName}</strong><span>{item.profileCategory?.replaceAll('_', ' ')} · {item.studentEmail}</span>
          <button className="student-secondary-button" type="button" disabled={busy} onClick={() => showDetail(item.requestId)}>Review request</button>
        </li>)}</ul> : <p className="student-muted">There are no pending student verification requests.</p>}
        {page ? <div className="admin-pagination"><button className="student-secondary-button" type="button" disabled={page.first || loading} onClick={() => { setLoading(true); setPageNumber((value) => value - 1) }}>Previous</button>
          <span>Page {page.page + 1} of {Math.max(page.totalPages, 1)}</span>
          <button className="student-secondary-button" type="button" disabled={page.last || loading} onClick={() => { setLoading(true); setPageNumber((value) => value + 1) }}>Next</button></div> : null}
      </article>
      <article className="panel student-panel"><div className="student-panel-heading"><div><p className="eyebrow">REQUEST DETAILS</p><h2>{selected ? `Request ${selected.requestId}` : 'Select a request'}</h2></div></div>
        {selected ? <>
          <dl className="student-profile-details">
            <div><dt>Student</dt><dd>{selected.studentName} · {selected.studentEmail}</dd></div>
            <div><dt>Category</dt><dd>{selected.profileCategory?.replaceAll('_', ' ')}</dd></div>
            <div><dt>Institution</dt><dd>{selected.institutionName}</dd></div>
            <div><dt>Registration number</dt><dd>{selected.registrationNumber}</dd></div>
            <div><dt>Department</dt><dd>{selected.department}</dd></div>
            <div><dt>Graduation year</dt><dd>{selected.graduationYear}</dd></div>
            <div><dt>Email OTP verified</dt><dd>{selected.emailVerifiedAt ? new Date(selected.emailVerifiedAt).toLocaleString() : 'Not verified'}</dd></div>
            <div><dt>Status</dt><dd>{selected.status}</dd></div>
            {selected.reviewReason ? <div><dt>Review reason</dt><dd>{selected.reviewReason}</dd></div> : null}
            {selected.reviewedAt ? <div><dt>Reviewed</dt><dd>{new Date(selected.reviewedAt).toLocaleString()}
              {selected.reviewerId ? ` · Admin ${selected.reviewerId}` : ''}</dd></div> : null}
          </dl>
          <h3>Education documents</h3>
          {selected.documents?.length ? <ul className="student-simple-list">{selected.documents.map((document) => <li key={document.id}>
            <strong>{document.documentType.replaceAll('_', ' ')}</strong><span>{document.originalFilename} · {(document.fileSize / 1024).toFixed(0)} KB</span>
            <button className="student-secondary-button" type="button" disabled={busy} onClick={() => download(document)}>Download securely</button>
          </li>)}</ul> : <p className="student-muted">No documents found.</p>}
          {selected.status === 'PENDING' ? <form className="student-profile-form" onSubmit={review}>
            <label>Decision<select required value={decision} onChange={(event) => setDecision(event.target.value)}>
              <option value="">Select decision</option><option value="VERIFIED">Approve · Verified</option>
              <option value="REJECTED">Reject</option><option value="NEEDS_RESUBMISSION">Request resubmission</option>
            </select></label>
            {decision && decision !== 'VERIFIED' ? <label>Reason (required)<textarea required maxLength="2000" rows="3" value={reason} onChange={(event) => setReason(event.target.value)} /></label> : null}
            <button className="button primary" type="submit" disabled={busy || !decision}>{busy ? 'Saving…' : 'Record decision'}</button>
          </form> : <p className="student-muted">This request has already been reviewed and cannot be changed.</p>}
        </> : <p className="student-muted">Choose a pending request to inspect its details and documents.</p>}
      </article>
    </section>
  </>
}
