import { useState } from 'react'
import { apiRequest } from '../services/apiClient.js'

export default function CompanyLegalDetailsEditor({ company, onSaved }) {
  const [details, setDetails] = useState(() => ({
    legalName: company.legalName || '',
    legalForm: company.legalForm || '',
    cinLlpin: company.cinLlpin || '',
    gstin: company.gstin || '',
    officialBusinessEmail: company.officialBusinessEmail || '',
    registeredAddress: company.registeredAddress || '',
    incorporationDate: company.incorporationDate || '',
  }))
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')

  if (company.verificationStatus !== 'PENDING') return null

  async function save(event) {
    event.preventDefault()
    setBusy(true)
    setError('')
    setMessage('')
    try {
      await apiRequest(`/admin/companies/${company.id}/legal-details`, {
        method: 'PUT',
        body: { ...details, cinLlpin: details.cinLlpin.trim() || null, gstin: details.gstin.trim() || null,
          incorporationDate: details.incorporationDate || null },
      })
      setMessage('Legal details saved.')
      onSaved?.()
    } catch (requestError) {
      setError(requestError.message || 'Legal details could not be saved.')
    } finally {
      setBusy(false)
    }
  }

  function update(event) {
    setDetails((current) => ({ ...current, [event.target.name]: event.target.value }))
  }

  return (
    <details className="company-detail-editor">
      <summary>Edit legal details</summary>
      {error ? <p className="admin-feedback error-feedback" role="alert">{error}</p> : null}
      {message ? <p className="admin-feedback success-feedback" role="status">{message}</p> : null}
      <form className="company-detail-form" onSubmit={save}>
        <label>Legal name<input name="legalName" required maxLength="200" value={details.legalName} onChange={update} /></label>
        <label>Legal form
          <select name="legalForm" required value={details.legalForm} onChange={update}>
            <option value="">Select legal form</option>
            <option value="PRIVATE_LIMITED">Private limited</option>
            <option value="PUBLIC_LIMITED">Public limited</option>
            <option value="LIMITED_LIABILITY_PARTNERSHIP">LLP</option>
            <option value="PARTNERSHIP">Partnership</option>
            <option value="SOLE_PROPRIETORSHIP">Sole proprietorship</option>
            <option value="OTHER">Other</option>
          </select>
        </label>
        <label>CIN / LLPIN<input name="cinLlpin" maxLength="21" value={details.cinLlpin} onChange={update} /></label>
        <label>GSTIN (optional)<input name="gstin" maxLength="15" value={details.gstin} onChange={update} /></label>
        <label>Official business email<input name="officialBusinessEmail" type="email" required maxLength="254" value={details.officialBusinessEmail} onChange={update} /></label>
        <label>Incorporation date<input name="incorporationDate" type="date" value={details.incorporationDate} onChange={update} /></label>
        <label className="company-address-field">Registered address<textarea name="registeredAddress" required maxLength="2000" rows="2" value={details.registeredAddress} onChange={update} /></label>
        <button className="admin-action-button" type="submit" disabled={busy}>{busy ? 'Saving…' : 'Save details'}</button>
      </form>
    </details>
  )
}
