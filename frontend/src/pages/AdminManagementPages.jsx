import { useEffect, useState } from 'react'
import PageHeader from '../components/PageHeader.jsx'
import { apiRequest } from '../services/apiClient.js'
import CompanyVerificationDocuments from '../components/CompanyVerificationDocuments.jsx'
import CompanyLegalDetailsEditor from '../components/CompanyLegalDetailsEditor.jsx'

const pageConfigs = {
  students: {
    title: 'Students',
    description: 'Review student accounts registered in HireTrack.',
    emptyLabel: 'students',
    defaultSort: 'id',
    columns: [
      { label: 'ID', field: 'id', sort: 'id' },
      { label: 'Full name', field: 'fullName', sort: 'fullName' },
      { label: 'Email', field: 'email', sort: 'email' },
      { label: 'Phone', field: 'phone' },
      { label: 'Account status', field: 'accountStatus', sort: 'accountStatus', type: 'status' },
    ],
  },
  recruiters: {
    title: 'Recruiters',
    description: 'Review recruiter profiles and their linked companies.',
    emptyLabel: 'recruiters',
    defaultSort: 'id',
    columns: [
      { label: 'Profile ID', field: 'id', sort: 'id' },
      { label: 'User ID', field: 'userId' },
      { label: 'Company ID', field: 'companyId' },
      { label: 'Designation', field: 'designation', sort: 'designation' },
    ],
  },
  companies: {
    title: 'Companies',
    description: 'Review company details and verification status.',
    emptyLabel: 'companies',
    defaultSort: 'createdAt',
    columns: [
      { label: 'ID', field: 'id', sort: 'id' },
      { label: 'Company', field: 'companyName', sort: 'companyName' },
      { label: 'Legal name', field: 'legalName' },
      { label: 'Legal form', field: 'legalForm', type: 'status' },
      { label: 'CIN / LLPIN', field: 'cinLlpin' },
      { label: 'GSTIN', field: 'gstin' },
      { label: 'Business email', field: 'officialBusinessEmail' },
      { label: 'Registered address', field: 'registeredAddress' },
      { label: 'Incorporated', field: 'incorporationDate', type: 'date' },
      { label: 'Incorporated', field: 'incorporationDate', type: 'date' },
      { label: 'Industry', field: 'industry' },
      { label: 'Location', field: 'location' },
      { label: 'Verification', field: 'verificationStatus', sort: 'verificationStatus', type: 'status' },
      { label: 'Review reason', field: 'reviewReason' },
      { label: 'Reviewed', field: 'reviewedAt', type: 'date' },
      { label: 'Created', field: 'createdAt', sort: 'createdAt', type: 'date' },
    ],
  },
  jobs: {
    title: 'Jobs',
    description: 'Review job postings and their current status.',
    emptyLabel: 'jobs',
    defaultSort: 'title',
    columns: [
      { label: 'ID', field: 'id', sort: 'id' },
      { label: 'Title', field: 'title', sort: 'title' },
      { label: 'Company ID', field: 'companyId' },
      { label: 'Employment type', field: 'employmentType', type: 'status' },
      { label: 'Status', field: 'jobStatus', sort: 'jobStatus', type: 'status' },
      { label: 'Application deadline', field: 'applicationDeadline', type: 'date' },
    ],
  },
  applications: {
    title: 'Applications',
    description: 'Review application records and their status.',
    emptyLabel: 'applications',
    defaultSort: 'appliedAt',
    columns: [
      { label: 'ID', field: 'id', sort: 'id' },
      { label: 'Student profile ID', field: 'studentProfileId' },
      { label: 'Job ID', field: 'jobId' },
      { label: 'Status', field: 'applicationStatus', sort: 'applicationStatus', type: 'status' },
      { label: 'Applied', field: 'appliedAt', sort: 'appliedAt', type: 'date' },
    ],
  },
}

const PAGE_SIZE_OPTIONS = [10, 20, 50, 100]
const emptyCompanyForm = {
  companyName: '',
  description: '',
  website: '',
  industry: '',
  location: '',
  legalName: '',
  legalForm: '',
  cinLlpin: '',
  gstin: '',
  officialBusinessEmail: '',
  registeredAddress: '',
  incorporationDate: '',
}

function displayStatus(value) {
  if (!value) return '—'
  return String(value).toLowerCase().split('_').map((word) => word.charAt(0).toUpperCase() + word.slice(1)).join(' ')
}

function displayDate(value) {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : date.toLocaleString()
}

function formatCell(row, column) {
  const value = row[column.field]
  if (column.type === 'status') return displayStatus(value)
  if (column.type === 'date') return displayDate(value)
  return value === null || value === undefined || value === '' ? '—' : value
}

function isPagedResponse(value) {
  return value && Array.isArray(value.content)
    && Number.isInteger(value.page) && value.page >= 0
    && Number.isInteger(value.size) && value.size > 0
    && Number.isFinite(value.totalElements) && value.totalElements >= 0
    && Number.isInteger(value.totalPages) && value.totalPages >= 0
    && typeof value.first === 'boolean' && typeof value.last === 'boolean'
}

export default function AdminManagementPage({ resource }) {
  const config = pageConfigs[resource]
  const [pageData, setPageData] = useState(null)
  const [page, setPage] = useState(0)
  const [pageSize, setPageSize] = useState(20)
  const [sortField, setSortField] = useState(config.defaultSort)
  const [sortDirection, setSortDirection] = useState('desc')
  const [refreshKey, setRefreshKey] = useState(0)
  const [isLoading, setIsLoading] = useState(true)
  const [listError, setListError] = useState('')
  const [actionError, setActionError] = useState('')
  const [actionMessage, setActionMessage] = useState('')
  const [updatingCompanyId, setUpdatingCompanyId] = useState(null)
  const [userId, setUserId] = useState('')
  const [companyId, setCompanyId] = useState('')
  const [designation, setDesignation] = useState('')
  const [isOnboarding, setIsOnboarding] = useState(false)
  const [onboardingError, setOnboardingError] = useState('')
  const [onboardingMessage, setOnboardingMessage] = useState('')
  const [onboardingStudents, setOnboardingStudents] = useState([])
  const [onboardingCompanies, setOnboardingCompanies] = useState([])
  const [onboardingOptionsError, setOnboardingOptionsError] = useState('')
  const [onboardingOptionsLoading, setOnboardingOptionsLoading] = useState(resource === 'recruiters')
  const [companyForm, setCompanyForm] = useState(emptyCompanyForm)
  const [isCreatingCompany, setIsCreatingCompany] = useState(false)
  const [companyCreateError, setCompanyCreateError] = useState('')
  const [companyCreateMessage, setCompanyCreateMessage] = useState('')
  const [companyValidationErrors, setCompanyValidationErrors] = useState({})

  useEffect(() => {
    let active = true
    const query = new URLSearchParams({
      page: String(page),
      size: String(pageSize),
      sort: `${sortField},${sortDirection}`,
    })

    apiRequest(`/admin/${resource}?${query.toString()}`)
      .then((response) => {
        if (!isPagedResponse(response)) throw new Error('The server returned an unexpected page format.')
        if (active) setPageData(response)
      })
      .catch((requestError) => {
        if (active) setListError(requestError.message || `Could not load ${config.emptyLabel}.`)
      })
      .finally(() => {
        if (active) setIsLoading(false)
      })

    return () => { active = false }
  }, [resource, config.emptyLabel, page, pageSize, sortField, sortDirection, refreshKey])

  useEffect(() => {
    if (resource !== 'recruiters') return undefined
    let active = true
    Promise.all([
      apiRequest('/admin/students?page=0&size=100&sort=fullName,asc'),
      apiRequest('/admin/companies?page=0&size=100&sort=companyName,asc'),
    ]).then(([studentsResponse, companiesResponse]) => {
      if (!isPagedResponse(studentsResponse) || !isPagedResponse(companiesResponse)) {
        throw new Error('The server returned an unexpected onboarding options format.')
      }
      if (active) {
        setOnboardingStudents(studentsResponse.content.filter((student) => student.role === 'STUDENT' && student.accountStatus === 'ACTIVE'))
        setOnboardingCompanies(companiesResponse.content.filter((company) => company.verificationStatus === 'VERIFIED'))
      }
    }).catch((requestError) => {
      if (active) setOnboardingOptionsError(requestError.message || 'Eligible students and verified companies could not be loaded.')
    }).finally(() => {
      if (active) setOnboardingOptionsLoading(false)
    })
    return () => { active = false }
  }, [resource, refreshKey])

  function refreshList() {
    setListError('')
    setIsLoading(true)
    if (resource === 'recruiters') {
      setOnboardingOptionsError('')
      setOnboardingOptionsLoading(true)
    }
    setRefreshKey((value) => value + 1)
  }

  function changePage(nextPage) {
    setListError('')
    setIsLoading(true)
    setPage(nextPage)
  }

  function changePageSize(event) {
    setListError('')
    setIsLoading(true)
    setPageSize(Number(event.target.value))
    setPage(0)
  }

  function changeSort(field) {
    setListError('')
    setIsLoading(true)
    if (field === sortField) setSortDirection((direction) => direction === 'asc' ? 'desc' : 'asc')
    else {
      setSortField(field)
      setSortDirection('asc')
    }
    setPage(0)
  }

  async function verifyCompany(company, status) {
    const action = status === 'VERIFIED' ? 'verify' : 'reject'
    let reason = null
    if (status === 'REJECTED') {
      reason = window.prompt(`Enter a reason for rejecting ${company.companyName}:`)
      if (reason === null) return
      if (!reason.trim()) { setActionError('A reason is required to reject a company.'); return }
    }
    if (!window.confirm(`Are you sure you want to ${action} ${company.companyName}?`)) return

    setUpdatingCompanyId(company.id)
    setActionError('')
    setActionMessage('')
    try {
      await apiRequest(`/admin/companies/${company.id}/verification`, {
        method: 'PATCH',
        body: { status, reason: reason?.trim() || null },
      })
      setActionMessage(`${company.companyName} was ${status.toLowerCase()}.`)
      refreshList()
    } catch (requestError) {
      setActionError(requestError.message || `Could not ${action} this company.`)
    } finally {
      setUpdatingCompanyId(null)
    }
  }

  function updateCompanyField(event) {
    const { name, value } = event.target
    setCompanyForm((current) => ({ ...current, [name]: value }))
    setCompanyValidationErrors((current) => ({ ...current, [name]: '' }))
    setCompanyCreateError('')
  }

  async function createCompany(event) {
    event.preventDefault()
    setCompanyCreateError('')
    setCompanyCreateMessage('')
    setCompanyValidationErrors({})

    const request = {
      companyName: companyForm.companyName.trim(),
      description: companyForm.description.trim() || null,
      website: companyForm.website.trim() || null,
      industry: companyForm.industry.trim() || null,
      location: companyForm.location.trim() || null,
      legalName: companyForm.legalName.trim(),
      legalForm: companyForm.legalForm,
      cinLlpin: companyForm.cinLlpin.trim() || null,
      gstin: companyForm.gstin.trim() || null,
      officialBusinessEmail: companyForm.officialBusinessEmail.trim(),
      registeredAddress: companyForm.registeredAddress.trim(),
      incorporationDate: companyForm.incorporationDate || null,
    }
    const validationErrors = {}
    if (!request.companyName) validationErrors.companyName = 'Company name is required.'
    if (request.companyName.length > 180) validationErrors.companyName = 'Company name must be 180 characters or fewer.'
    if (request.website?.length > 2048) validationErrors.website = 'Website must be 2048 characters or fewer.'
    if (request.industry?.length > 120) validationErrors.industry = 'Industry must be 120 characters or fewer.'
    if (request.location?.length > 180) validationErrors.location = 'Location must be 180 characters or fewer.'
    if (!request.legalName) validationErrors.legalName = 'Legal name is required.'
    if (!request.legalForm) validationErrors.legalForm = 'Select a legal form.'
    if ((request.legalForm === 'PRIVATE_LIMITED' || request.legalForm === 'PUBLIC_LIMITED') && !/^[A-Z0-9]{21}$/i.test(request.cinLlpin || '')) {
      validationErrors.cinLlpin = 'A limited company requires a 21-character CIN.'
    }
    if (request.legalForm === 'LIMITED_LIABILITY_PARTNERSHIP' && !/^[A-Z0-9]{7}$/i.test(request.cinLlpin || '')) {
      validationErrors.cinLlpin = 'An LLP requires a 7-character LLPIN.'
    }
    if (!request.officialBusinessEmail || request.officialBusinessEmail.length > 254
      || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(request.officialBusinessEmail)) {
      validationErrors.officialBusinessEmail = 'Enter a valid official business email.'
    }
    if (!request.registeredAddress || request.registeredAddress.length > 2000) {
      validationErrors.registeredAddress = 'Registered address is required (maximum 2000 characters).'
    }
    if (request.gstin && !/^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][A-Z0-9]Z[A-Z0-9]$/i.test(request.gstin)) {
      validationErrors.gstin = 'Enter a valid 15-character GSTIN.'
    }
    if (Object.keys(validationErrors).length) {
      setCompanyValidationErrors(validationErrors)
      return
    }

    setIsCreatingCompany(true)
    try {
      const created = await apiRequest('/companies', { method: 'POST', body: request })
      setCompanyForm(emptyCompanyForm)
      setCompanyCreateMessage(
        `${created.companyName} was created with ${displayStatus(created.verificationStatus)} verification status.`,
      )
      setPage(0)
      setSortField('createdAt')
      setSortDirection('desc')
      refreshList()
    } catch (requestError) {
      setCompanyCreateError(requestError.message || 'The company could not be created.')
      setCompanyValidationErrors(requestError.validationErrors || {})
    } finally {
      setIsCreatingCompany(false)
    }
  }

  async function onboardRecruiter(event) {
    event.preventDefault()
    setOnboardingError('')
    setOnboardingMessage('')
    const parsedUserId = Number(userId)
    const parsedCompanyId = Number(companyId)
    if (!Number.isSafeInteger(parsedUserId) || parsedUserId <= 0
      || !Number.isSafeInteger(parsedCompanyId) || parsedCompanyId <= 0) {
      setOnboardingError('Enter a valid positive student user ID and verified company ID.')
      return
    }
    if (designation.length > 120) {
      setOnboardingError('Designation must be 120 characters or fewer.')
      return
    }

    setIsOnboarding(true)
    try {
      const created = await apiRequest('/admin/recruiters', {
        method: 'POST',
        body: {
          userId: parsedUserId,
          companyId: parsedCompanyId,
          designation: designation.trim() || null,
        },
      })
      setOnboardingMessage(`Recruiter profile ${created.id} was created for user ${created.userId}.`)
      setUserId('')
      setCompanyId('')
      setDesignation('')
      refreshList()
    } catch (requestError) {
      setOnboardingError(requestError.message || 'Recruiter onboarding could not be completed.')
    } finally {
      setIsOnboarding(false)
    }
  }

  function renderActions(row) {
    if (resource !== 'companies') return '—'
    const disabled = updatingCompanyId !== null
    return (
      <div className="admin-company-actions">
        <CompanyLegalDetailsEditor company={row} onSaved={refreshList} />
        <details className="company-documents-details">
          <summary>Documents</summary>
          <CompanyVerificationDocuments company={row} onUploaded={refreshList} />
        </details>
        {row.verificationStatus === 'PENDING' ? <div className="admin-row-actions">
          <button className="admin-action-button verify-action" type="button" disabled={disabled}
            onClick={() => verifyCompany(row, 'VERIFIED')}>
            {updatingCompanyId === row.id ? 'Saving…' : 'Approve'}
          </button>
          <button className="admin-action-button reject-action" type="button" disabled={disabled}
            onClick={() => verifyCompany(row, 'REJECTED')}>Reject</button>
        </div> : <span className="admin-review-audit">Reviewer ID {row.reviewerId ?? '—'}</span>}
      </div>
    )
  }

  const pageTitle = config.title
  const totalPages = pageData?.totalPages ?? 0

  return (
    <>
      <PageHeader eyebrow="PLACEMENT OFFICE" title={pageTitle} description={config.description}
        action={<button className="button admin-refresh" type="button" onClick={refreshList} disabled={isLoading}>
          {isLoading ? 'Loading…' : 'Refresh'}
        </button>} />

      {resource === 'recruiters' ? (
        <section className="panel admin-onboarding-panel">
          <div className="admin-panel-heading">
            <div><p className="eyebrow">ADMIN ACTION</p><h2>Onboard a recruiter</h2></div>
          </div>
          <p className="admin-help-text">
            Select an active student and a verified company. HireTrack checks eligibility and company status again before creating the profile. The picker shows the first 100 results from each Admin list; use the management tables to check IDs beyond those options.
          </p>
          {onboardingOptionsError ? <p className="admin-feedback error-feedback" role="alert">{onboardingOptionsError}</p> : null}
          {onboardingError ? <p className="admin-feedback error-feedback" role="alert">{onboardingError}</p> : null}
          {onboardingMessage ? <p className="admin-feedback success-feedback" role="status">{onboardingMessage}</p> : null}
          <form className="admin-onboarding-form" onSubmit={onboardRecruiter}>
            <label>Active student user ID
              <input type="number" min="1" step="1" list="active-student-options" required value={userId}
                disabled={onboardingOptionsLoading || Boolean(onboardingOptionsError)} onChange={(event) => setUserId(event.target.value)} />
              <datalist id="active-student-options">
                {onboardingStudents.map((student) => <option key={student.id} value={student.id} label={`${student.fullName} (${student.email})`} />)}
              </datalist>
            </label>
            <label>Verified company ID
              <input type="number" min="1" step="1" list="verified-company-options" required value={companyId}
                disabled={onboardingOptionsLoading || Boolean(onboardingOptionsError)} onChange={(event) => setCompanyId(event.target.value)} />
              <datalist id="verified-company-options">
                {onboardingCompanies.map((company) => <option key={company.id} value={company.id} label={`${company.companyName}${company.industry ? ` · ${company.industry}` : ''}${company.location ? ` · ${company.location}` : ''}`} />)}
              </datalist>
            </label>
            <label>Designation <span>(optional)</span>
              <input type="text" maxLength="120" value={designation} onChange={(event) => setDesignation(event.target.value)} placeholder="e.g. HR Manager" />
            </label>
            <button className="button primary" type="submit" disabled={isOnboarding || onboardingOptionsLoading || Boolean(onboardingOptionsError)}>
              {isOnboarding ? 'Onboarding…' : 'Create recruiter profile'}
            </button>
          </form>
        </section>
      ) : null}

      {resource === 'companies' ? (
        <section className="panel admin-onboarding-panel">
          <div className="admin-panel-heading">
            <div><p className="eyebrow">ADMIN ACTION</p><h2>Create a company</h2></div>
          </div>
          <p className="admin-help-text">New companies start with PENDING verification and can be reviewed from this list.</p>
          {companyCreateError ? <p className="admin-feedback error-feedback" role="alert">{companyCreateError}</p> : null}
          {companyCreateMessage ? <p className="admin-feedback success-feedback" role="status">{companyCreateMessage}</p> : null}
          <form className="admin-onboarding-form admin-company-create-form" onSubmit={createCompany}>
            <label>Company name <span>(required)</span>
              <input name="companyName" type="text" required maxLength="180" value={companyForm.companyName}
                aria-invalid={Boolean(companyValidationErrors.companyName)} onChange={updateCompanyField} />
              {companyValidationErrors.companyName ? <span className="company-field-error">{companyValidationErrors.companyName}</span> : null}
            </label>
            <label>Legal name <span>(required)</span>
              <input name="legalName" type="text" required maxLength="200" value={companyForm.legalName}
                aria-invalid={Boolean(companyValidationErrors.legalName)} onChange={updateCompanyField} />
              {companyValidationErrors.legalName ? <span className="company-field-error">{companyValidationErrors.legalName}</span> : null}
            </label>
            <label>Legal form <span>(required)</span>
              <select name="legalForm" required value={companyForm.legalForm} onChange={updateCompanyField}>
                <option value="">Select legal form</option>
                <option value="PRIVATE_LIMITED">Private limited</option>
                <option value="PUBLIC_LIMITED">Public limited</option>
                <option value="LIMITED_LIABILITY_PARTNERSHIP">LLP</option>
                <option value="PARTNERSHIP">Partnership</option>
                <option value="SOLE_PROPRIETORSHIP">Sole proprietorship</option>
                <option value="OTHER">Other</option>
              </select>
              {companyValidationErrors.legalForm ? <span className="company-field-error">{companyValidationErrors.legalForm}</span> : null}
            </label>
            <label>CIN / LLPIN <span>(as applicable)</span>
              <input name="cinLlpin" type="text" maxLength="21" pattern="([A-Za-z0-9]{7}|[A-Za-z0-9]{21})"
                required={companyForm.legalForm === 'PRIVATE_LIMITED' || companyForm.legalForm === 'PUBLIC_LIMITED' || companyForm.legalForm === 'LIMITED_LIABILITY_PARTNERSHIP'}
                value={companyForm.cinLlpin} aria-invalid={Boolean(companyValidationErrors.cinLlpin)} onChange={updateCompanyField} />
              {companyValidationErrors.cinLlpin ? <span className="company-field-error">{companyValidationErrors.cinLlpin}</span> : null}
            </label>
            <label>GSTIN <span>(optional)</span>
              <input name="gstin" type="text" maxLength="15" value={companyForm.gstin}
                aria-invalid={Boolean(companyValidationErrors.gstin)} onChange={updateCompanyField} />
              {companyValidationErrors.gstin ? <span className="company-field-error">{companyValidationErrors.gstin}</span> : null}
            </label>
            <label>Official business email <span>(required)</span>
              <input name="officialBusinessEmail" type="email" required maxLength="254" value={companyForm.officialBusinessEmail}
                aria-invalid={Boolean(companyValidationErrors.officialBusinessEmail)} onChange={updateCompanyField} />
              {companyValidationErrors.officialBusinessEmail ? <span className="company-field-error">{companyValidationErrors.officialBusinessEmail}</span> : null}
            </label>
            <label>Incorporation date <span>(optional)</span>
              <input name="incorporationDate" type="date" value={companyForm.incorporationDate} onChange={updateCompanyField} />
            </label>
            <label className="company-registered-address">Registered address <span>(required)</span>
              <textarea name="registeredAddress" required maxLength="2000" rows="2" value={companyForm.registeredAddress}
                aria-invalid={Boolean(companyValidationErrors.registeredAddress)} onChange={updateCompanyField} />
              {companyValidationErrors.registeredAddress ? <span className="company-field-error">{companyValidationErrors.registeredAddress}</span> : null}
            </label>
            <label>Website <span>(optional)</span>
              <input name="website" type="text" maxLength="2048" value={companyForm.website}
                aria-invalid={Boolean(companyValidationErrors.website)} onChange={updateCompanyField} />
              {companyValidationErrors.website ? <span className="company-field-error">{companyValidationErrors.website}</span> : null}
            </label>
            <label>Industry <span>(optional)</span>
              <input name="industry" type="text" maxLength="120" value={companyForm.industry}
                aria-invalid={Boolean(companyValidationErrors.industry)} onChange={updateCompanyField} />
              {companyValidationErrors.industry ? <span className="company-field-error">{companyValidationErrors.industry}</span> : null}
            </label>
            <label>Location <span>(optional)</span>
              <input name="location" type="text" maxLength="180" value={companyForm.location}
                aria-invalid={Boolean(companyValidationErrors.location)} onChange={updateCompanyField} />
              {companyValidationErrors.location ? <span className="company-field-error">{companyValidationErrors.location}</span> : null}
            </label>
            <label className="company-description-field">Description <span>(optional)</span>
              <textarea name="description" value={companyForm.description} onChange={updateCompanyField} rows="3" />
            </label>
            <button className="button primary" type="submit" disabled={isCreatingCompany}>
              {isCreatingCompany ? 'Creating…' : 'Create company'}
            </button>
          </form>
        </section>
      ) : null}

      {resource === 'companies' && actionError ? <p className="admin-feedback error-feedback" role="alert">{actionError}</p> : null}
      {resource === 'companies' && actionMessage ? <p className="admin-feedback success-feedback" role="status">{actionMessage}</p> : null}

      {isLoading ? (
        <section className="panel admin-table-state" role="status" aria-live="polite">Loading {config.emptyLabel}…</section>
      ) : listError ? (
        <section className="panel admin-table-state admin-table-error" role="alert">
          <div><strong>Could not load {config.emptyLabel}</strong><p>{listError}</p></div>
          <button className="button primary" type="button" onClick={refreshList}>Try again</button>
        </section>
      ) : pageData?.content.length === 0 ? (
        <section className="panel admin-table-state" aria-live="polite">No {config.emptyLabel} found.</section>
      ) : (
        <>
          <div className="panel admin-table-panel">
            <div className="admin-table-scroll">
              <table className="admin-table" aria-busy={isLoading}>
                <thead><tr>
                  {config.columns.map((column) => (
                    <th key={column.field} scope="col">
                      {column.sort ? (
                        <button className="admin-sort-button" type="button" onClick={() => changeSort(column.sort)}>
                          {column.label}{sortField === column.sort ? (sortDirection === 'asc' ? ' ↑' : ' ↓') : ''}
                        </button>
                      ) : column.label}
                    </th>
                  ))}
                  {resource === 'companies' ? <th scope="col">Actions</th> : null}
                </tr></thead>
                <tbody>
                  {pageData.content.map((row) => (
                    <tr key={row.id}>
                      {config.columns.map((column) => (
                        <td key={column.field}>
                          {column.type === 'status'
                            ? <span className={`admin-status status-${String(row[column.field] || '').toLowerCase()}`}>{formatCell(row, column)}</span>
                            : formatCell(row, column)}
                        </td>
                      ))}
                      {resource === 'companies' ? <td>{renderActions(row)}</td> : null}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="admin-pagination">
              <label>Rows per page
                <select value={pageSize} onChange={changePageSize}>
                  {PAGE_SIZE_OPTIONS.map((size) => <option key={size} value={size}>{size}</option>)}
                </select>
              </label>
              <span>{pageData.totalElements.toLocaleString()} total</span>
              <div className="pagination-controls">
                <span>Page {totalPages === 0 ? 0 : pageData.page + 1} of {totalPages}</span>
                <button type="button" className="admin-page-button" disabled={pageData.first || isLoading}
                  onClick={() => changePage(pageData.page - 1)}>Previous</button>
                <button type="button" className="admin-page-button" disabled={pageData.last || isLoading}
                  onClick={() => changePage(pageData.page + 1)}>Next</button>
              </div>
            </div>
          </div>
        </>
      )}
    </>
  )
}
