import { useEffect, useState } from 'react'
import { apiRequest } from '../services/apiClient.js'

const DOCUMENT_TYPES = [
  ['CERTIFICATE_OF_INCORPORATION', 'Certificate of incorporation'],
  ['LLP_REGISTRATION_CERTIFICATE', 'LLP registration certificate'],
  ['GST_CERTIFICATE', 'GST certificate'],
  ['REGISTERED_ADDRESS_PROOF', 'Registered address proof'],
  ['AUTHORIZATION_LETTER', 'Authorization letter'],
  ['OTHER', 'Other'],
]

function blankLegalDetails() {
  return { legalName: '', legalForm: '', cinLlpin: '', gstin: '', officialBusinessEmail: '', registeredAddress: '', incorporationDate: '' }
}

export default function RecruiterCompanyVerification() {
  const [company, setCompany] = useState(null)
  const [details, setDetails] = useState(blankLegalDetails)
  const [documents, setDocuments] = useState([])
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const [documentType, setDocumentType] = useState(DOCUMENT_TYPES[0][0])
  const [file, setFile] = useState(null)
  const [reload, setReload] = useState(0)

  useEffect(() => {
    let active = true
    async function loadSubmission() {
      const [companyResult, documentResult] = await Promise.allSettled([
        apiRequest('/recruiters/me/company/verification'),
        apiRequest('/recruiters/me/company/verification/documents'),
      ])
      if (!active) return
      const problems = []
      if (companyResult.status === 'fulfilled') {
        setCompany(companyResult.value)
        setDetails({ ...blankLegalDetails(), ...companyResult.value,
          cinLlpin: companyResult.value.cinLlpin || '', gstin: companyResult.value.gstin || '',
          incorporationDate: companyResult.value.incorporationDate || '' })
      } else {
        setCompany(null)
        problems.push(companyResult.reason?.message || 'Company verification details could not be loaded.')
      }
      if (documentResult.status === 'fulfilled' && Array.isArray(documentResult.value)) setDocuments(documentResult.value)
      else {
        setDocuments([])
        if (documentResult.status === 'rejected') problems.push(documentResult.reason?.message || 'Company documents could not be loaded.')
      }
      setError(problems.join(' '))
      setLoading(false)
    }
    loadSubmission().catch((requestError) => {
      if (active) {
        setError(requestError.message || 'Company verification could not be loaded.')
        setLoading(false)
      }
    })
    return () => { active = false }
  }, [reload])

  function updateDetails(event) {
    setDetails((current) => ({ ...current, [event.target.name]: event.target.value }))
  }

  async function saveDetails(event) {
    event.preventDefault()
    setBusy(true)
    setError('')
    setMessage('')
    try {
      await apiRequest('/recruiters/me/company/verification/legal-details', {
        method: 'PUT',
        body: { ...details, cinLlpin: details.cinLlpin.trim() || null, gstin: details.gstin.trim() || null,
          incorporationDate: details.incorporationDate || null },
      })
      setMessage('Company legal details saved. Verification remains pending until an Admin reviews the submission.')
      setLoading(true)
      setReload((value) => value + 1)
    } catch (requestError) {
      setError(requestError.message || 'Company legal details could not be saved.')
    } finally {
      setBusy(false)
    }
  }

  async function uploadDocument(event) {
    event.preventDefault()
    if (!file) { setError('Select a company verification document.'); return }
    if (file.size > 10 * 1024 * 1024) { setError('The selected file must be 10 MB or smaller.'); return }
    const form = new FormData()
    form.append('documentType', documentType)
    form.append('file', file)
    setBusy(true)
    setError('')
    setMessage('')
    try {
      await apiRequest('/recruiters/me/company/verification/documents', { method: 'POST', body: form })
      setFile(null)
      event.currentTarget.reset()
      setMessage('Document uploaded to private storage for Admin review.')
      setLoading(true)
      setReload((value) => value + 1)
    } catch (requestError) {
      setError(requestError.message || 'The document could not be uploaded.')
    } finally {
      setBusy(false)
    }
  }

  async function downloadDocument(document) {
    setBusy(true)
    setError('')
    try {
      const blob = await apiRequest(`/companies/${company.id}/verification-documents/${document.id}`, { responseType: 'blob' })
      const url = URL.createObjectURL(blob)
      const anchor = window.document.createElement('a')
      anchor.href = url
      anchor.download = document.originalFilename
      anchor.click()
      window.setTimeout(() => URL.revokeObjectURL(url), 1000)
    } catch (requestError) {
      setError(requestError.message || 'The document could not be downloaded.')
    } finally {
      setBusy(false)
    }
  }

  const editable = company?.verificationStatus === 'PENDING'

  return (
    <section className="panel recruiter-company-verification">
      <div className="student-panel-heading">
        <div><p className="eyebrow">COMPANY VERIFICATION</p><h2>Legal details and documents</h2></div>
        <button className="student-secondary-button" type="button" disabled={loading || busy} onClick={() => {
          setError('')
          setLoading(true)
          setReload((value) => value + 1)
        }}>Refresh</button>
      </div>
      {loading ? <p role="status">Loading company verification…</p> : null}
      {error ? <p className="student-inline-error" role="alert">{error}</p> : null}
      {message ? <p className="student-success" role="status">{message}</p> : null}
      {!loading && company ? <>
        <p className="student-muted">Current status: <strong>{company.verificationStatus}</strong>. Recruiters cannot change this decision.</p>
        {editable ? <>
          <form className="company-detail-form" onSubmit={saveDetails}>
            <label>Legal name<input name="legalName" required maxLength="200" value={details.legalName || ''} onChange={updateDetails} /></label>
            <label>Legal form<select name="legalForm" required value={details.legalForm || ''} onChange={updateDetails}>
              <option value="">Select legal form</option><option value="PRIVATE_LIMITED">Private limited</option>
              <option value="PUBLIC_LIMITED">Public limited</option><option value="LIMITED_LIABILITY_PARTNERSHIP">LLP</option>
              <option value="PARTNERSHIP">Partnership</option><option value="SOLE_PROPRIETORSHIP">Sole proprietorship</option><option value="OTHER">Other</option>
            </select></label>
            <label>CIN / LLPIN<input name="cinLlpin" maxLength="21" value={details.cinLlpin || ''} onChange={updateDetails} /></label>
            <label>GSTIN (optional)<input name="gstin" maxLength="15" value={details.gstin || ''} onChange={updateDetails} /></label>
            <label>Official business email<input name="officialBusinessEmail" type="email" required maxLength="254" value={details.officialBusinessEmail || ''} onChange={updateDetails} /></label>
            <label>Incorporation date<input name="incorporationDate" type="date" value={details.incorporationDate || ''} onChange={updateDetails} /></label>
            <label className="company-address-field">Registered address<textarea name="registeredAddress" required maxLength="2000" rows="2" value={details.registeredAddress || ''} onChange={updateDetails} /></label>
            <button className="button primary" type="submit" disabled={busy}>{busy ? 'Saving…' : 'Save legal details'}</button>
          </form>
          <form className="company-document-upload" onSubmit={uploadDocument}>
            <label>Document type<select value={documentType} onChange={(event) => setDocumentType(event.target.value)}>
              {DOCUMENT_TYPES.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select></label>
            <label>PDF, JPEG or PNG (maximum 10 MB)<input type="file" required disabled={busy}
              accept="application/pdf,image/jpeg,image/png" onChange={(event) => setFile(event.target.files?.[0] || null)} /></label>
            <button className="button primary" type="submit" disabled={busy}>{busy ? 'Uploading…' : 'Upload private document'}</button>
          </form>
        </> : <p className="student-muted">This company is not pending review. Its verification decision is read-only here; contact an Admin if the company needs further review.</p>}
        <h3>Submitted documents</h3>
        {documents.length ? <ul className="student-simple-list">{documents.map((document) => <li key={document.id}>
          <strong>{document.documentType.replaceAll('_', ' ')}</strong><span>{document.originalFilename} · {(document.fileSize / 1024).toFixed(0)} KB</span>
          <button className="student-secondary-button" type="button" disabled={busy} onClick={() => downloadDocument(document)}>Download securely</button>
        </li>)}</ul> : <p className="student-muted">No verification documents have been submitted.</p>}
      </> : null}
    </section>
  )
}
