import { useCallback, useEffect, useState } from 'react'
import PageHeader from '../components/PageHeader.jsx'
import { useAuth } from '../context/auth.js'
import { apiRequest } from '../services/apiClient.js'

const blankProfile = {
  registrationNumber: '',
  department: '',
  graduationYear: '',
  cgpa: '',
  resumeUrl: '',
  bio: '',
}

function toForm(profile) {
  return {
    registrationNumber: profile?.registrationNumber ?? '',
    department: profile?.department ?? '',
    graduationYear: profile?.graduationYear ?? '',
    cgpa: profile?.cgpa ?? '',
    resumeUrl: profile?.resumeUrl ?? '',
    bio: profile?.bio ?? '',
  }
}

function displayValue(value) {
  return value === null || value === undefined || value === '' ? 'Not provided' : value
}

export default function StudentProfilePage() {
  const { user } = useAuth()
  const [profile, setProfile] = useState(null)
  const [form, setForm] = useState(blankProfile)
  const [isMissing, setIsMissing] = useState(false)
  const [isLoading, setIsLoading] = useState(true)
  const [isEditing, setIsEditing] = useState(false)
  const [isSaving, setIsSaving] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [retryKey, setRetryKey] = useState(0)
  const [resume, setResume] = useState(null)
  const [resumeError, setResumeError] = useState('')
  const [resumeBusy, setResumeBusy] = useState(false)

  const loadProfile = useCallback(async (active) => {
    try {
      const result = await apiRequest('/students/me/profile')
      if (!active()) return
      setProfile(result)
      setForm(toForm(result))
      setIsMissing(false)
      setIsEditing(false)
      setError('')
    } catch (loadError) {
      if (!active()) return
      if (loadError.status === 404) {
        setProfile(null)
        setForm(blankProfile)
        setIsMissing(true)
        setIsEditing(true)
        setError('')
      } else {
        setError(loadError.message || 'Your profile could not be loaded.')
      }
    } finally {
      if (active()) setIsLoading(false)
    }
  }, [])

  useEffect(() => {
    let mounted = true
    Promise.resolve().then(() => {
      if (mounted) return loadProfile(() => mounted)
      return undefined
    })
    return () => { mounted = false }
  }, [loadProfile, retryKey])

  useEffect(() => {
    let active = true
    apiRequest('/students/me/resume').then((value) => { if (active) setResume(value) })
      .catch((loadError) => {
        if (!active) return
        if (loadError.status === 404) setResume(null)
        else setResumeError(loadError.message || 'Resume information could not be loaded.')
      })
    return () => { active = false }
  }, [retryKey])

  async function uploadResume(event) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    setResumeError('')
    if (!file.name.toLowerCase().endsWith('.pdf') || file.type !== 'application/pdf') {
      setResumeError('Choose a PDF file.'); return
    }
    if (file.size > 5 * 1024 * 1024) { setResumeError('The PDF must be 5 MB or smaller.'); return }
    const data = new FormData()
    data.append('file', file)
    setResumeBusy(true)
    try {
      const saved = await apiRequest('/students/me/resume', { method: 'PUT', body: data })
      setResume(saved)
      setSuccess('Your resume was uploaded securely.')
    } catch (uploadError) {
      setResumeError(uploadError.message || 'Resume upload failed. Your previous resume was kept.')
    } finally { setResumeBusy(false) }
  }

  async function downloadResume() {
    setResumeError('')
    try {
      const blob = await apiRequest('/students/me/resume/download', { responseType: 'blob' })
      const url = URL.createObjectURL(blob)
      const anchor = document.createElement('a')
      anchor.href = url
      anchor.download = resume?.filename || 'resume.pdf'
      anchor.click()
      window.setTimeout(() => URL.revokeObjectURL(url), 1000)
    } catch (downloadError) { setResumeError(downloadError.message || 'Resume could not be downloaded.') }
  }

  function updateField(event) {
    const { name, value } = event.target
    setForm((current) => ({ ...current, [name]: value }))
  }

  function retryLoading() {
    setError('')
    setIsLoading(true)
    setRetryKey((value) => value + 1)
  }

  async function saveProfile(event) {
    event.preventDefault()
    setIsSaving(true)
    setError('')
    setSuccess('')
    const request = {
      registrationNumber: form.registrationNumber.trim() || null,
      department: form.department.trim() || null,
      graduationYear: form.graduationYear === '' ? null : Number(form.graduationYear),
      cgpa: form.cgpa === '' ? null : Number(form.cgpa),
      resumeUrl: form.resumeUrl.trim() || null,
      bio: form.bio.trim() || null,
    }
    try {
      const saved = await apiRequest('/students/me/profile', {
        method: isMissing ? 'POST' : 'PUT',
        body: request,
      })
      setProfile(saved)
      setForm(toForm(saved))
      setIsMissing(false)
      setIsEditing(false)
      setSuccess(isMissing ? 'Your student profile was created.' : 'Your profile changes were saved.')
    } catch (saveError) {
      setError(saveError.message || 'Your profile could not be saved.')
    } finally {
      setIsSaving(false)
    }
  }

  function startEditing() {
    setForm(toForm(profile))
    setSuccess('')
    setError('')
    setIsEditing(true)
  }

  return (
    <>
      <PageHeader eyebrow="STUDENT WORKSPACE" title="My profile"
        description="Review and maintain the profile information used for your placement activity."
        action={!isLoading && profile && !isEditing
          ? <button className="button student-refresh" type="button" onClick={startEditing}>Edit profile</button>
          : null} />

      {isLoading ? <section className="panel dashboard-state" role="status">Loading your profile…</section> : null}

      {!isLoading && error ? <section className="panel dashboard-state student-error" role="alert">
        <p>{error}</p>
        <button className="student-secondary-button" type="button" onClick={retryLoading}>Retry</button>
      </section> : null}

      {!isLoading && !error && profile && !isEditing ? <section className="panel student-profile-page-panel">
        <dl className="student-profile-details">
          <div><dt>Full name</dt><dd>{displayValue(user?.fullName)}</dd></div>
          <div><dt>Registration number</dt><dd>{displayValue(profile.registrationNumber)}</dd></div>
          <div><dt>Department</dt><dd>{displayValue(profile.department)}</dd></div>
          <div><dt>Graduation year</dt><dd>{displayValue(profile.graduationYear)}</dd></div>
          <div><dt>CGPA</dt><dd>{displayValue(profile.cgpa)}</dd></div>
          <div><dt>Resume</dt><dd>{resume?.filename || 'Not uploaded'}</dd></div>
          <div className="student-profile-bio"><dt>Bio</dt><dd>{displayValue(profile.bio)}</dd></div>
        </dl>
      </section> : null}

      {!isLoading && !error && isEditing ? <section className="panel student-profile-page-panel">
        {isMissing ? <p className="student-muted">No profile exists yet. Add your details and create one.</p> : null}
        <form className="student-profile-form" onSubmit={saveProfile}>
          <label>Full name<input value={user?.fullName || ''} readOnly aria-readonly="true" /></label>
          <label>Registration number<input name="registrationNumber" maxLength="64" value={form.registrationNumber} onChange={updateField} /></label>
          <label>Department<input name="department" maxLength="120" value={form.department} onChange={updateField} /></label>
          <label>Graduation year<input name="graduationYear" type="number" min="1" value={form.graduationYear} onChange={updateField} /></label>
          <label>CGPA<input name="cgpa" type="number" min="0" max="999.99" step="0.01" value={form.cgpa} onChange={updateField} /></label>
          <div className="student-profile-wide">
            <strong>Private PDF resume</strong>
            <p className="student-muted">{resume ? `Current file: ${resume.filename}` : 'No resume uploaded. A resume is required before applying.'}</p>
            <label>Upload or replace resume (PDF, up to 5 MB)
              <input type="file" accept="application/pdf,.pdf" onChange={uploadResume} disabled={resumeBusy || isMissing} />
            </label>
            {isMissing ? <p className="student-muted">Create your profile before uploading a resume.</p> : null}
            {resumeBusy ? <p role="status">Uploading securely…</p> : null}
            {resume ? <button className="student-secondary-button" type="button" onClick={downloadResume}>Download current resume</button> : null}
            {resumeError ? <p className="student-inline-error" role="alert">{resumeError}</p> : null}
          </div>
          <label className="student-profile-wide">Bio<textarea name="bio" value={form.bio} onChange={updateField} rows="4" /></label>
          {success ? <p className="student-success" role="status">{success}</p> : null}
          {error ? <p className="student-inline-error" role="alert">{error}</p> : null}
          <div className="student-profile-actions">
            {!isMissing && profile ? <button className="student-secondary-button" type="button" disabled={isSaving} onClick={() => { setForm(toForm(profile)); setIsEditing(false); setError('') }}>Cancel</button> : null}
            <button className="button primary" type="submit" disabled={isSaving}>{isSaving ? 'Saving…' : isMissing ? 'Create profile' : 'Save changes'}</button>
          </div>
        </form>
      </section> : null}
    </>
  )
}
