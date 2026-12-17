import { useEffect, useState } from 'react'
import { apiRequest } from '../services/apiClient.js'

const documentTypes = [
  ['CERTIFICATE_OF_INCORPORATION', 'Certificate of incorporation'],
  ['LLP_REGISTRATION_CERTIFICATE', 'LLP registration certificate'],
  ['GST_CERTIFICATE', 'GST certificate'],
  ['REGISTERED_ADDRESS_PROOF', 'Registered address proof'],
  ['AUTHORIZATION_LETTER', 'Authorization letter'],
  ['OTHER', 'Other'],
]

export default function CompanyVerificationDocuments({ company, onUploaded }) {
  const [documents, setDocuments] = useState([])
  const [documentType, setDocumentType] = useState(documentTypes[0][0])
  const [file, setFile] = useState(null)
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const [reload, setReload] = useState(0)

  useEffect(() => {
    let active = true
    apiRequest(`/admin/companies/${company.id}/documents`)
      .then((result) => { if (active) setDocuments(Array.isArray(result) ? result : []) })
      .catch((requestError) => { if (active) setError(requestError.message || 'Company documents could not be loaded.') })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [company.id, reload])

  async function upload(event) {
    event.preventDefault()
    const formElement = event.currentTarget
    if (!file) { setError('Choose a document to upload.'); return }
    if (file.size > 10 * 1024 * 1024) { setError('Choose a file that is 10 MB or smaller.'); return }
    setBusy(true)
    setError('')
    setMessage('')
    const form = new FormData()
    form.append('documentType', documentType)
    form.append('file', file)
    try {
      await apiRequest(`/admin/companies/${company.id}/documents`, { method: 'POST', body: form })
      setFile(null)
      formElement.reset()
      setMessage('Verification document uploaded to private storage.')
      setReload((value) => value + 1)
      onUploaded?.()
    } catch (requestError) {
      setError(requestError.message || 'The document could not be uploaded.')
    } finally {
      setBusy(false)
    }
  }

  async function download(document) {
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

  return (
    <div className="company-document-panel">
      {loading ? <p role="status">Loading documents…</p> : null}
      {error ? <p className="admin-feedback error-feedback" role="alert">{error}</p> : null}
      {message ? <p className="admin-feedback success-feedback" role="status">{message}</p> : null}
      {!loading && documents.length === 0 ? <p>No verification documents have been submitted.</p> : null}
      {documents.length ? <ul className="company-document-list">
        {documents.map((document) => (
          <li key={document.id}>
            <span><strong>{document.documentType.replaceAll('_', ' ')}</strong> · {document.originalFilename} · {(document.fileSize / 1024).toFixed(0)} KB</span>
            <button className="admin-action-button" type="button" disabled={busy} onClick={() => download(document)}>Download securely</button>
          </li>
        ))}
      </ul> : null}
      {company.verificationStatus === 'PENDING' ? (
        <form className="company-document-upload" onSubmit={upload}>
          <label>Document type
            <select value={documentType} onChange={(event) => setDocumentType(event.target.value)}>
              {documentTypes.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select>
          </label>
          <label>PDF, JPEG or PNG (maximum 10 MB)
            <input type="file" accept="application/pdf,image/jpeg,image/png" required disabled={busy}
              onChange={(event) => setFile(event.target.files?.[0] || null)} />
          </label>
          <button className="admin-action-button" type="submit" disabled={busy}>{busy ? 'Working…' : 'Upload document'}</button>
        </form>
      ) : null}
    </div>
  )
}
