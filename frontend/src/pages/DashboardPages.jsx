import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import MetricCard from '../components/MetricCard.jsx'
import PageHeader from '../components/PageHeader.jsx'
import { useAuth } from '../context/auth.js'
import { apiRequest } from '../services/apiClient.js'
import RecruiterCompanyVerification from '../components/RecruiterCompanyVerification.jsx'
import ComingSoonFeatures from '../components/ComingSoonFeatures.jsx'

function errorMessage(error, fallback) {
  return error?.message || fallback
}

function formatDate(value) {
  if (!value) return 'Date not provided'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? 'Date not provided' : date.toLocaleString()
}

function isPagedResponse(value) {
  return value && Array.isArray(value.content)
    && Number.isInteger(value.page) && value.page >= 0
    && Number.isInteger(value.size) && value.size > 0
    && Number.isFinite(value.totalElements) && value.totalElements >= 0
    && Number.isInteger(value.totalPages) && value.totalPages >= 0
    && typeof value.first === 'boolean' && typeof value.last === 'boolean'
}

const EMPTY_JOB_FORM = {
  title: '',
  description: '',
  employmentType: '',
  location: '',
  minimumCgpa: '',
  graduationYear: '',
  applicationDeadline: '',
}

export function StudentDashboard() {
  const { user } = useAuth()
  const [profile, setProfile] = useState(null)
  const [resume, setResume] = useState(null)
  const [profileMissing, setProfileMissing] = useState(false)
  const [jobs, setJobs] = useState([])
  const [companies, setCompanies] = useState([])
  const [applications, setApplications] = useState([])
  const [interviews, setInterviews] = useState([])
  const [notifications, setNotifications] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [profileError, setProfileError] = useState('')
  const [applyingJobId, setApplyingJobId] = useState(null)
  const [applicationMessage, setApplicationMessage] = useState('')
  const [applicationError, setApplicationError] = useState('')
  const [selectedJob, setSelectedJob] = useState(null)
  const [refreshKey, setRefreshKey] = useState(0)

  useEffect(() => {
    let active = true

    async function loadDashboard() {
      const [profileResult, jobsResult, companiesResult, applicationsResult, notificationsResult, resumeResult] = await Promise.allSettled([
        apiRequest('/students/me/profile'),
        apiRequest('/jobs'),
        apiRequest('/companies/verified'),
        apiRequest('/applications/me'),
        apiRequest('/notifications/me'),
        apiRequest('/students/me/resume'),
      ])
      if (!active) return

      if (profileResult.status === 'fulfilled') {
        setProfile(profileResult.value)
        setProfileMissing(false)
        setProfileError('')
      } else if (profileResult.reason?.status === 404) {
        setProfile(null)
        setProfileMissing(true)
        setProfileError('')
      } else {
        setProfileError(errorMessage(profileResult.reason, 'Could not load your student profile.'))
      }

      if (resumeResult.status === 'fulfilled') setResume(resumeResult.value)
      else if (resumeResult.reason?.status === 404) setResume(null)

      const failures = []
      if (jobsResult.status === 'fulfilled' && Array.isArray(jobsResult.value)) setJobs(jobsResult.value)
      else failures.push(jobsResult.status === 'rejected' ? errorMessage(jobsResult.reason, 'Open jobs could not be loaded.') : 'The jobs response was unexpected.')

      if (companiesResult.status === 'fulfilled' && Array.isArray(companiesResult.value)) setCompanies(companiesResult.value)
      else failures.push(companiesResult.status === 'rejected' ? errorMessage(companiesResult.reason, 'Verified companies could not be loaded.') : 'The companies response was unexpected.')

      if (applicationsResult.status === 'fulfilled' && Array.isArray(applicationsResult.value)) setApplications(applicationsResult.value)
      else if (profileResult.status === 'rejected' && profileResult.reason?.status === 404) setApplications([])
      else failures.push(applicationsResult.status === 'rejected' ? errorMessage(applicationsResult.reason, 'Your applications could not be loaded.') : 'The applications response was unexpected.')

      if (notificationsResult.status === 'fulfilled' && Array.isArray(notificationsResult.value)) setNotifications(notificationsResult.value)
      else failures.push(notificationsResult.status === 'rejected' ? errorMessage(notificationsResult.reason, 'Notifications could not be loaded.') : 'The notifications response was unexpected.')

      setError(failures.join(' '))

      const ownApplications = applicationsResult.status === 'fulfilled' && Array.isArray(applicationsResult.value)
        ? applicationsResult.value : []
      const interviewResults = await Promise.allSettled(ownApplications.map((application) =>
        apiRequest(`/interviews/application/${application.id}`)))
      if (!active) return
      const interviewFailure = interviewResults.some((result) => result.status === 'rejected')
      setInterviews(interviewResults.flatMap((result) =>
        result.status === 'fulfilled' && Array.isArray(result.value) ? result.value : []))
      if (interviewFailure) setError((current) => [current, 'Some interview details could not be loaded.'].filter(Boolean).join(' '))
      setLoading(false)
    }

    loadDashboard().catch((loadError) => {
      if (active) {
        setError(errorMessage(loadError, 'The dashboard could not be loaded.'))
        setLoading(false)
      }
    })
    return () => { active = false }
  }, [refreshKey])

  const companyNames = useMemo(() => new Map(companies.map((company) => [company.id, company.companyName])), [companies])
  const applicationCounts = useMemo(() => applications.reduce((counts, application) => {
    const status = application.applicationStatus || 'UNKNOWN'
    counts[status] = (counts[status] || 0) + 1
    return counts
  }, {}), [applications])
  const appliedJobIds = useMemo(() => new Set(applications.map((application) => application.jobId)), [applications])
  const upcomingInterviews = interviews.filter((interview) => ['SCHEDULED', 'RESCHEDULED'].includes(interview.interviewStatus)
    && interview.interviewDate && new Date(interview.interviewDate) >= new Date())
    .sort((a, b) => new Date(a.interviewDate) - new Date(b.interviewDate))
  const recentNotifications = [...notifications].sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt)).slice(0, 5)

  function refreshDashboard() {
    setLoading(true)
    setError('')
    setRefreshKey((value) => value + 1)
  }

  async function showJob(jobId) {
    setSelectedJob(null)
    setApplicationError('')
    try {
      setSelectedJob(await apiRequest(`/jobs/${jobId}`))
    } catch (jobError) {
      setApplicationError(errorMessage(jobError, 'Job details could not be loaded.'))
    }
  }

  async function applyToJob(jobId) {
    setApplyingJobId(jobId)
    setApplicationError('')
    setApplicationMessage('')
    try {
      const created = await apiRequest('/applications', {
        method: 'POST',
      body: { jobId },
      })
      setApplications((current) => [...current, created])
      setApplicationMessage('Your application was submitted.')
      refreshDashboard()
    } catch (applyError) {
      setApplicationError(errorMessage(applyError, 'Your application could not be submitted.'))
    } finally {
      setApplyingJobId(null)
    }
  }

  return (
    <>
      <PageHeader eyebrow="STUDENT WORKSPACE" title={`Welcome${user?.fullName ? `, ${user.fullName}` : ''}`}
        description="Your placement activity and opportunities, using your HireTrack account data."
        action={<button className="button student-refresh" type="button" disabled={loading} onClick={refreshDashboard}>{loading ? 'Loading…' : 'Refresh'}</button>} />

      {loading ? <section className="panel dashboard-state" role="status">Loading your dashboard…</section> : null}
      {!loading && error ? <section className="panel dashboard-state student-error" role="alert"><p>{error}</p><button className="button" type="button" onClick={refreshDashboard}>Retry</button></section> : null}

      {!loading ? <>
        <section className="metric-grid" aria-label="Your application summary">
          <MetricCard label="Applications" value={applications.length.toLocaleString()} detail="Your submitted applications" tone="violet" icon="↗" />
          <MetricCard label="Open jobs" value={jobs.length.toLocaleString()} detail="Currently available listings" tone="blue" icon="▤" />
          <MetricCard label="Verified companies" value={companies.length.toLocaleString()} detail="Approved organizations" tone="green" icon="✓" />
          <MetricCard label="Upcoming interviews" value={upcomingInterviews.length.toLocaleString()} detail="Scheduled in the future" tone="amber" icon="▣" />
        </section>
        <ComingSoonFeatures />

        <section className="student-content-grid">
          <article className="panel student-panel">
            <div className="student-panel-heading"><div><p className="eyebrow">YOUR PROFILE</p><h2>Student details</h2></div><Link className="student-profile-link" to="/student/profile">{profileMissing ? 'Create profile' : 'View profile'}</Link></div>
            {profileError ? <p className="student-inline-error" role="alert">{profileError}</p> : null}
            {profileMissing ? <p className="student-muted">You do not have a student profile yet. Create one to apply for jobs.</p> : null}
            {profile ? <div className="student-profile-summary">
              <span>Registration number: <strong>{profile.registrationNumber || 'Not provided'}</strong></span>
              <span>Department: <strong>{profile.department || 'Not provided'}</strong></span>
              <span>Graduation year: <strong>{profile.graduationYear ?? 'Not provided'}</strong></span>
              <span>CGPA: <strong>{profile.cgpa ?? 'Not provided'}</strong></span>
              <span>Resume: <strong>{resume?.filename || 'Not uploaded'}</strong></span>
              {profile.bio ? <p>{profile.bio}</p> : null}
            </div> : null}
            {!profile && !profileMissing && !profileError ? <p className="student-muted">Loading profile information…</p> : null}
            {profileError ? <button className="student-secondary-button" type="button" onClick={() => setRefreshKey((value) => value + 1)}>Retry profile load</button> : null}
          </article>

          <article className="panel student-panel">
            <div className="student-panel-heading"><div><p className="eyebrow">APPLICATIONS</p><h2>Your status summary</h2></div></div>
            {applications.length ? <div className="student-status-list">{Object.entries(applicationCounts).map(([status, count]) =>
              <div key={status}><span>{status.toLowerCase().replaceAll('_', ' ')}</span><strong>{count}</strong></div>)}</div>
              : <p className="student-muted">No applications yet. Browse open jobs to get started.</p>}
            <h3 className="student-subheading">Interviews</h3>
            {interviews.length ? <ul className="student-simple-list">{[...interviews].sort((a, b) => new Date(a.interviewDate) - new Date(b.interviewDate)).map((interview) => <li key={interview.id}>
              <strong>{applications.find((application) => application.id === interview.applicationId)?.jobTitle || `Application ${interview.applicationId}`} · {formatDate(interview.interviewDate)}</strong>
              <span>{interview.interviewMode?.replaceAll('_', ' ') || 'Interview'} · {interview.interviewStatus?.replaceAll('_', ' ')}</span>
              {interview.meetingLink ? <a href={interview.meetingLink} target="_blank" rel="noreferrer">Meeting link</a> : null}
            </li>)}</ul> : <p className="student-muted">No interviews are associated with your applications.</p>}
          </article>

          <article className="panel student-panel student-wide-panel">
            <div className="student-panel-heading"><div><p className="eyebrow">OPPORTUNITIES</p><h2>Open jobs</h2></div><span>{jobs.length} available</span></div>
            {jobs.length ? <div className="student-job-list">{jobs.map((job) => <div className="student-job" key={job.id}>
              <div><h3>{job.title}</h3><p>{companyNames.get(job.companyId) || `Company ${job.companyId}`} · {job.location || 'Location not specified'}</p>
                <small>{job.employmentType?.replaceAll('_', ' ') || 'Employment type not specified'} · {job.applicationDeadline ? `Deadline ${formatDate(job.applicationDeadline)}` : 'No deadline provided'}</small></div>
              <div className="student-job-actions"><button className="student-secondary-button" type="button" onClick={() => showJob(job.id)}>Details</button>
                <button className="button primary" type="button" disabled={appliedJobIds.has(job.id) || applyingJobId === job.id || !profile || !resume}
                  title={!profile ? 'Load or create your profile before applying' : !resume ? 'Upload a PDF resume before applying' : undefined} onClick={() => applyToJob(job.id)}>
                  {applyingJobId === job.id ? 'Applying…' : appliedJobIds.has(job.id) ? 'Applied' : 'Apply'}
                </button></div>
            </div>)}</div> : <p className="student-muted">No open jobs are available right now.</p>}
            {selectedJob ? <div className="student-job-detail"><button type="button" className="student-secondary-button" onClick={() => setSelectedJob(null)}>Close details</button>
              <h3>{selectedJob.title}</h3><p>{selectedJob.description || 'No description provided.'}</p>
              <p>Minimum CGPA: {selectedJob.minimumCgpa ?? 'Not specified'} · Graduation year: {selectedJob.graduationYear ?? 'Not specified'}</p></div> : null}
            {applicationError ? <p className="student-inline-error" role="alert">{applicationError}</p> : null}
            {applicationMessage ? <p className="student-success" role="status">{applicationMessage}</p> : null}
          </article>

          <article className="panel student-panel">
            <div className="student-panel-heading"><div><p className="eyebrow">VERIFIED ORGANIZATIONS</p><h2>Companies</h2></div></div>
            {companies.length ? <ul className="student-simple-list">{companies.map((company) => <li key={company.id}>
              <strong>{company.companyName}</strong><span>{[company.industry, company.location].filter(Boolean).join(' · ') || 'Company details not provided'}</span>
            </li>)}</ul> : <p className="student-muted">No verified companies are available.</p>}
          </article>

          <article className="panel student-panel">
            <div className="student-panel-heading"><div><p className="eyebrow">UPDATES</p><h2>Recent notifications</h2></div></div>
            {recentNotifications.length ? <ul className="student-simple-list">{recentNotifications.map((notification) => <li key={notification.id}>
              <strong>{notification.title}</strong><span>{notification.message}</span><small>{formatDate(notification.createdAt)}{notification.read ? ' · Read' : ' · Unread'}</small>
            </li>)}</ul> : <p className="student-muted">You have no notifications.</p>}
          </article>

          <article className="panel student-panel student-wide-panel">
            <div className="student-panel-heading"><div><p className="eyebrow">APPLICATION HISTORY</p><h2>Your applications</h2></div></div>
            {applications.length ? <div className="student-application-list">{applications.map((application) => {
              const job = jobs.find((item) => item.id === application.jobId)
              return <div key={application.id}><strong>{application.jobTitle || job?.title || `Job ${application.jobId}`}</strong>
                <span>{application.companyName || companyNames.get(job?.companyId) || 'Company details unavailable'}</span>
                <span className="admin-status">{application.applicationStatus?.replaceAll('_', ' ') || 'Unknown status'}</span>
                <small>Applied {formatDate(application.appliedAt)}</small></div>
            })}</div> : <p className="student-muted">Your submitted applications will appear here.</p>}
          </article>
        </section>
      </> : null}
      <p className="student-data-note">Your dashboard shows information returned by the HireTrack APIs. Status and eligibility rules are enforced by the server.</p>
    </>
  )
}
export function RecruiterDashboard() {
  const { user } = useAuth()
  const [profile, setProfile] = useState(null)
  const [statistics, setStatistics] = useState(null)
  const [jobsPage, setJobsPage] = useState(null)
  const [applications, setApplications] = useState(null)
  const [interviews, setInterviews] = useState(null)
  const [notifications, setNotifications] = useState(null)
  const [isLoading, setIsLoading] = useState(true)
  const [errors, setErrors] = useState([])
  const [refreshKey, setRefreshKey] = useState(0)
  const [jobPage, setJobPage] = useState(0)
  const [updatingInterviewId, setUpdatingInterviewId] = useState(null)
  const [interviewActionError, setInterviewActionError] = useState('')
  const [interviewActionMessage, setInterviewActionMessage] = useState('')
  const [jobForm, setJobForm] = useState(EMPTY_JOB_FORM)
  const [jobFormErrors, setJobFormErrors] = useState({})
  const [jobCreateError, setJobCreateError] = useState('')
  const [jobCreateMessage, setJobCreateMessage] = useState('')
  const [isCreatingJob, setIsCreatingJob] = useState(false)
  const [updatingJobId, setUpdatingJobId] = useState(null)
  const [jobActionError, setJobActionError] = useState('')
  const [jobActionMessage, setJobActionMessage] = useState('')
  const [expandedJobId, setExpandedJobId] = useState(null)
  const [applicationsJobId, setApplicationsJobId] = useState(null)
  const [applicationStatusSelections, setApplicationStatusSelections] = useState({})
  const [updatingApplicationId, setUpdatingApplicationId] = useState(null)
  const [applicationStatusError, setApplicationStatusError] = useState('')
  const [applicationStatusMessage, setApplicationStatusMessage] = useState('')
  const [interviewForm, setInterviewForm] = useState({ applicationId: '', interviewDate: '', interviewMode: '', meetingLink: '', remarks: '' })
  const [interviewFormErrors, setInterviewFormErrors] = useState({})
  const [isSchedulingInterview, setIsSchedulingInterview] = useState(false)
  const [interviewScheduleError, setInterviewScheduleError] = useState('')
  const [interviewScheduleMessage, setInterviewScheduleMessage] = useState('')

  useEffect(() => {
    let active = true
    async function loadDashboard() {
      const query = new URLSearchParams({ page: String(jobPage), size: '10', sort: 'createdAt,desc' })
      const [profileResult, statsResult, jobsResult, notificationResult] = await Promise.allSettled([
        apiRequest('/recruiters/me/profile'),
        apiRequest('/recruiters/me/dashboard'),
        apiRequest(`/recruiters/me/jobs?${query.toString()}`),
        apiRequest('/notifications/me'),
      ])
      if (!active) return
      const problems = []
      if (profileResult.status === 'fulfilled') setProfile(profileResult.value)
      else { setProfile(null); problems.push(errorMessage(profileResult.reason, 'Recruiter profile could not be loaded.')) }
      if (statsResult.status === 'fulfilled') setStatistics(statsResult.value)
      else { setStatistics(null); problems.push(errorMessage(statsResult.reason, 'Dashboard metrics could not be loaded.')) }
      if (jobsResult.status === 'fulfilled' && isPagedResponse(jobsResult.value)) setJobsPage(jobsResult.value)
      else {
        setJobsPage(null)
        problems.push(jobsResult.status === 'rejected'
          ? errorMessage(jobsResult.reason, 'Company jobs could not be loaded.')
          : 'The jobs response was unexpected.')
      }
      if (notificationResult.status === 'fulfilled' && Array.isArray(notificationResult.value)) setNotifications(notificationResult.value)
      else {
        setNotifications(null)
        problems.push(notificationResult.status === 'rejected'
          ? errorMessage(notificationResult.reason, 'Notifications could not be loaded.')
          : 'The notifications response was unexpected.')
      }

      const ownsJobsResult = jobsResult.status === 'fulfilled' && isPagedResponse(jobsResult.value)
      const ownedJobs = ownsJobsResult ? jobsResult.value.content : []
      const applicationResults = await Promise.allSettled(ownedJobs.map((job) => apiRequest(`/applications/job/${job.id}`)))
      if (!active) return
      const collectedApplications = []
      applicationResults.forEach((result, index) => {
        if (result.status === 'fulfilled' && Array.isArray(result.value)) {
          collectedApplications.push(...result.value.map((application) => ({ ...application, jobTitle: ownedJobs[index].title })))
        } else {
          problems.push(result.status === 'rejected'
            ? errorMessage(result.reason, `Applications for ${ownedJobs[index].title} could not be loaded.`)
            : `Applications for ${ownedJobs[index].title} returned an unexpected response.`)
        }
      })
      setApplications(ownsJobsResult ? collectedApplications : null)

      const interviewResults = await Promise.allSettled(collectedApplications.map((application) =>
        apiRequest(`/interviews/application/${application.id}`)))
      if (!active) return
      const collectedInterviews = []
      interviewResults.forEach((result, index) => {
        if (result.status === 'fulfilled' && Array.isArray(result.value)) {
          collectedInterviews.push(...result.value.map((interview) => ({ ...interview, jobTitle: collectedApplications[index].jobTitle })))
        } else {
          problems.push(result.status === 'rejected'
            ? errorMessage(result.reason, `Interview details for application ${collectedApplications[index].id} could not be loaded.`)
            : `Interview details for application ${collectedApplications[index].id} returned an unexpected response.`)
        }
      })
      setInterviews(ownsJobsResult ? collectedInterviews : null)
      setErrors(problems)
      setIsLoading(false)
    }
    loadDashboard().catch((loadError) => {
      if (active) {
        setErrors([errorMessage(loadError, 'The recruiter dashboard could not be loaded.')])
        setIsLoading(false)
      }
    })
    return () => { active = false }
  }, [refreshKey, jobPage])

  const recentNotifications = [...(notifications || [])].sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt)).slice(0, 8)
  const unreadCount = (notifications || []).filter((notification) => !notification.read).length
  const upcomingInterviews = (interviews || []).filter((interview) => ['SCHEDULED', 'RESCHEDULED'].includes(interview.interviewStatus)
    && interview.interviewDate && new Date(interview.interviewDate) >= new Date())
    .sort((a, b) => new Date(a.interviewDate) - new Date(b.interviewDate))
  const applicationsByJob = useMemo(() => (applications || []).reduce((grouped, application) => {
    grouped[application.jobId] = [...(grouped[application.jobId] || []), application]
    return grouped
  }, {}), [applications])

  function refreshDashboard() {
    setIsLoading(true)
    setErrors([])
    setRefreshKey((value) => value + 1)
  }

  function availableApplicationStatuses(status) {
    const transitions = {
      APPLIED: ['UNDER_REVIEW', 'REJECTED'],
      UNDER_REVIEW: ['SHORTLISTED', 'REJECTED'],
      SHORTLISTED: ['INTERVIEW_SCHEDULED', 'REJECTED'],
      INTERVIEW_SCHEDULED: ['SELECTED', 'REJECTED'],
      SELECTED: [],
      REJECTED: [],
    }
    return transitions[status] || []
  }

  async function changeApplicationStatus(application) {
    const applicationStatus = applicationStatusSelections[application.id]
    if (!applicationStatus) return
    const label = applicationStatus.replaceAll('_', ' ').toLowerCase()
    if (!window.confirm(`Change this application to ${label}? The student will be notified.`)) return
    setUpdatingApplicationId(application.id)
    setApplicationStatusError('')
    setApplicationStatusMessage('')
    try {
      await apiRequest(`/applications/${application.id}/status`, {
        method: 'PATCH',
        body: { applicationStatus },
      })
      setApplicationStatusSelections((current) => ({ ...current, [application.id]: '' }))
      setApplicationStatusMessage(`Application ${application.id} was updated to ${label}.`)
      refreshDashboard()
    } catch (requestError) {
      setApplicationStatusError(errorMessage(requestError, 'Application status could not be updated.'))
    } finally {
      setUpdatingApplicationId(null)
    }
  }

  function updateJobField(event) {
    const { name, value } = event.target
    setJobForm((current) => ({ ...current, [name]: value }))
    setJobFormErrors((current) => ({ ...current, [name]: '' }))
    setJobCreateError('')
  }

  async function createJob(event) {
    event.preventDefault()
    setJobCreateError('')
    setJobCreateMessage('')
    setJobFormErrors({})
    const title = jobForm.title.trim()
    const description = jobForm.description.trim()
    const validation = {}
    if (!title) validation.title = 'Job title is required.'
    if (title.length > 200) validation.title = 'Job title must be 200 characters or fewer.'
    if (!description) validation.description = 'Job description is required.'
    if (jobForm.location.trim().length > 180) validation.location = 'Location must be 180 characters or fewer.'
    const minimumCgpa = jobForm.minimumCgpa === '' ? null : Number(jobForm.minimumCgpa)
    if (minimumCgpa !== null && (!Number.isFinite(minimumCgpa) || minimumCgpa < 0 || minimumCgpa > 999.99
      || !/^\d{1,3}(\.\d{1,2})?$/.test(jobForm.minimumCgpa))) {
      validation.minimumCgpa = 'Enter a value from 0 to 999.99 with up to two decimal places.'
    }
    const graduationYear = jobForm.graduationYear === '' ? null : Number(jobForm.graduationYear)
    if (graduationYear !== null && (!Number.isSafeInteger(graduationYear) || graduationYear <= 0)) {
      validation.graduationYear = 'Graduation year must be a positive whole number.'
    }
    if (!jobForm.employmentType) validation.employmentType = 'Select an employment type.'
    if (!profile?.company?.id) validation.companyId = 'Recruiter company information is unavailable.'
    if (Object.keys(validation).length) {
      setJobFormErrors(validation)
      return
    }

    setIsCreatingJob(true)
    try {
      const created = await apiRequest('/jobs', {
        method: 'POST',
        body: {
          companyId: profile.company.id,
          title,
          description,
          employmentType: jobForm.employmentType,
          location: jobForm.location.trim() || null,
          minimumCgpa,
          graduationYear,
          applicationDeadline: jobForm.applicationDeadline || null,
        },
      })
      setJobForm(EMPTY_JOB_FORM)
      setJobCreateMessage(`${created.title} was created as a draft.`)
      setJobPage(0)
      refreshDashboard()
    } catch (requestError) {
      setJobCreateError(errorMessage(requestError, 'The job could not be created.'))
      setJobFormErrors(requestError.validationErrors || {})
    } finally {
      setIsCreatingJob(false)
    }
  }

  async function changeJobStatus(job, jobStatus) {
    const action = jobStatus === 'OPEN' ? 'publish' : jobStatus === 'CLOSED' ? 'close' : 'cancel'
    if (!window.confirm(`Are you sure you want to ${action} “${job.title}”?`)) return
    setUpdatingJobId(job.id)
    setJobActionError('')
    setJobActionMessage('')
    try {
      await apiRequest(`/jobs/${job.id}/status`, { method: 'PATCH', body: { jobStatus } })
      setJobActionMessage(`“${job.title}” is now ${jobStatus.toLowerCase()}.`)
      refreshDashboard()
    } catch (requestError) {
      setJobActionError(errorMessage(requestError, `The job could not be ${action}ed.`))
    } finally {
      setUpdatingJobId(null)
    }
  }

  async function updateInterviewStatus(interview, interviewStatus) {
    const verb = interviewStatus === 'CANCELLED' ? 'cancel' : 'mark as completed'
    if (!window.confirm(`Are you sure you want to ${verb} this interview?`)) return
    setUpdatingInterviewId(interview.id)
    setInterviewActionError('')
    setInterviewActionMessage('')
    try {
      await apiRequest(`/interviews/${interview.id}/status`, { method: 'PATCH', body: { interviewStatus } })
      setInterviewActionMessage(`Interview ${interview.id} was ${interviewStatus.toLowerCase()}.`)
      refreshDashboard()
    } catch (requestError) {
      setInterviewActionError(errorMessage(requestError, 'Interview status could not be updated.'))
    } finally {
      setUpdatingInterviewId(null)
    }
  }

  function updateInterviewField(event) {
    const { name, value } = event.target
    setInterviewForm((current) => ({ ...current, [name]: value }))
    setInterviewFormErrors((current) => ({ ...current, [name]: '' }))
    setInterviewScheduleError('')
  }

  async function scheduleInterview(event) {
    event.preventDefault()
    setInterviewScheduleError('')
    setInterviewScheduleMessage('')
    setInterviewFormErrors({})
    const errors = {}
    const applicationId = Number(interviewForm.applicationId)
    if (!Number.isSafeInteger(applicationId) || applicationId <= 0) errors.applicationId = 'Select an application.'
    const interviewDate = new Date(interviewForm.interviewDate)
    if (!interviewForm.interviewDate || Number.isNaN(interviewDate.getTime()) || interviewDate <= new Date()) {
      errors.interviewDate = 'Choose a future date and time.'
    }
    if (!['ONLINE', 'IN_PERSON', 'PHONE'].includes(interviewForm.interviewMode)) errors.interviewMode = 'Select an interview mode.'
    if (interviewForm.meetingLink.trim().length > 2048) errors.meetingLink = 'Meeting link must be 2048 characters or fewer.'
    if (Object.keys(errors).length) {
      setInterviewFormErrors(errors)
      return
    }
    setIsSchedulingInterview(true)
    try {
      await apiRequest('/interviews', {
        method: 'POST',
        body: {
          applicationId,
          interviewDate: interviewForm.interviewDate,
          interviewMode: interviewForm.interviewMode,
          meetingLink: interviewForm.meetingLink.trim() || null,
          remarks: interviewForm.remarks.trim() || null,
        },
      })
      setInterviewForm({ applicationId: '', interviewDate: '', interviewMode: '', meetingLink: '', remarks: '' })
      setInterviewScheduleMessage('Interview scheduled successfully.')
      refreshDashboard()
    } catch (requestError) {
      setInterviewScheduleError(errorMessage(requestError, 'Interview scheduling could not be completed.'))
      setInterviewFormErrors(requestError.validationErrors || {})
    } finally {
      setIsSchedulingInterview(false)
    }
  }

  return (
    <>
      <PageHeader eyebrow="RECRUITER WORKSPACE" title={`Welcome${user?.fullName ? `, ${user.fullName}` : ''}`}
        description="Your company’s hiring activity, applications and interview schedule."
        action={<button className="button student-refresh" type="button" disabled={isLoading} onClick={refreshDashboard}>{isLoading ? 'Loading…' : 'Refresh'}</button>} />
      {isLoading ? <section className="panel dashboard-state" role="status">Loading your recruiter dashboard…</section> : null}
      {!isLoading && errors.length ? <section className="panel dashboard-state dashboard-error" role="alert">
        <div><strong>Some dashboard data could not be loaded</strong><ul>{errors.map((message) => <li key={message}>{message}</li>)}</ul></div>
        <button className="button primary" type="button" onClick={refreshDashboard}>Retry</button>
      </section> : null}
      {!isLoading ? <>
      <section className="metric-grid" aria-label="Recruiter dashboard metrics">
        <MetricCard label="Total jobs" value={statistics?.totalJobs?.toLocaleString() ?? '—'} detail="All company job postings" tone="violet" icon="▤" />
        <MetricCard label="Open jobs" value={statistics?.openJobs?.toLocaleString() ?? '—'} detail="Currently accepting applications" tone="blue" icon="↗" />
        <MetricCard label="Applications" value={statistics?.totalApplications?.toLocaleString() ?? '—'} detail="Received across company jobs" tone="green" icon="＋" />
        <MetricCard label="Upcoming interviews" value={statistics?.upcomingInterviews?.toLocaleString() ?? '—'} detail="Scheduled in the future" tone="amber" icon="▣" />
      </section>
      <ComingSoonFeatures />
      <RecruiterCompanyVerification />
      <section className="panel recruiter-create-job-panel">
        <div className="student-panel-heading"><div><p className="eyebrow">HIRING</p><h2>Create a job</h2></div></div>
        <p className="student-muted">New jobs start as DRAFT. Required skills are not accepted by the current job API.</p>
        {jobCreateError ? <p className="student-inline-error" role="alert">{jobCreateError}</p> : null}
        {jobCreateMessage ? <p className="student-success" role="status">{jobCreateMessage}</p> : null}
        <form className="recruiter-job-form" onSubmit={createJob}>
          <label>Job title <span>(required)</span><input name="title" required maxLength="200" value={jobForm.title}
            aria-invalid={Boolean(jobFormErrors.title)} onChange={updateJobField} />
            {jobFormErrors.title ? <small className="recruiter-form-error">{jobFormErrors.title}</small> : null}</label>
          <label>Employment type <span>(required)</span><select name="employmentType" required value={jobForm.employmentType}
            aria-invalid={Boolean(jobFormErrors.employmentType)} onChange={updateJobField}>
            <option value="">Select type</option><option value="FULL_TIME">Full time</option><option value="PART_TIME">Part time</option>
            <option value="INTERNSHIP">Internship</option><option value="CONTRACT">Contract</option>
          </select>{jobFormErrors.employmentType ? <small className="recruiter-form-error">{jobFormErrors.employmentType}</small> : null}</label>
          <label>Location <span>(optional)</span><input name="location" maxLength="180" value={jobForm.location}
            aria-invalid={Boolean(jobFormErrors.location)} onChange={updateJobField} />
            {jobFormErrors.location ? <small className="recruiter-form-error">{jobFormErrors.location}</small> : null}</label>
          <label>Minimum CGPA <span>(optional)</span><input name="minimumCgpa" type="number" min="0" max="999.99" step="0.01" value={jobForm.minimumCgpa}
            aria-invalid={Boolean(jobFormErrors.minimumCgpa)} onChange={updateJobField} />
            {jobFormErrors.minimumCgpa ? <small className="recruiter-form-error">{jobFormErrors.minimumCgpa}</small> : null}</label>
          <label>Graduation year <span>(optional)</span><input name="graduationYear" type="number" min="1" step="1" value={jobForm.graduationYear}
            aria-invalid={Boolean(jobFormErrors.graduationYear)} onChange={updateJobField} />
            {jobFormErrors.graduationYear ? <small className="recruiter-form-error">{jobFormErrors.graduationYear}</small> : null}</label>
          <label>Application deadline <span>(optional)</span><input name="applicationDeadline" type="datetime-local" value={jobForm.applicationDeadline} onChange={updateJobField} /></label>
          <label className="recruiter-job-description">Description <span>(required)</span><textarea name="description" required rows="4" value={jobForm.description}
            aria-invalid={Boolean(jobFormErrors.description)} onChange={updateJobField} />
            {jobFormErrors.description ? <small className="recruiter-form-error">{jobFormErrors.description}</small> : null}</label>
          <button className="button primary" type="submit" disabled={isCreatingJob || isLoading || !profile?.company?.id}>
            {isCreatingJob ? 'Creating…' : 'Create draft job'}
          </button>
        </form>
      </section>
      {jobActionError ? <p className="student-inline-error" role="alert">{jobActionError}</p> : null}
      {jobActionMessage ? <p className="student-success" role="status">{jobActionMessage}</p> : null}
      {applicationStatusError ? <p className="student-inline-error" role="alert">{applicationStatusError}</p> : null}
      {applicationStatusMessage ? <p className="student-success" role="status">{applicationStatusMessage}</p> : null}
      <section className="student-content-grid recruiter-dashboard-grid">
        <article className="panel student-panel">
          <div className="student-panel-heading"><div><p className="eyebrow">YOUR COMPANY</p><h2>Recruiter profile</h2></div></div>
          {profile ? <div className="student-profile-summary">
            <span>Designation: <strong>{profile.designation || 'Not provided'}</strong></span>
            <span>Company: <strong>{profile.company?.companyName || 'Not provided'}</strong></span>
            <span>Verification: <strong>{profile.company?.verificationStatus || 'Not provided'}</strong></span>
            {profile.company?.industry ? <span>Industry: <strong>{profile.company.industry}</strong></span> : null}
            {profile.company?.location ? <span>Location: <strong>{profile.company.location}</strong></span> : null}
            {profile.company?.website ? <a href={profile.company.website} target="_blank" rel="noreferrer">Company website</a> : null}
          </div> : <p className="student-muted">Recruiter profile information is unavailable.</p>}
        </article>
        <article className="panel student-panel">
          <div className="student-panel-heading"><div><p className="eyebrow">UPDATES</p><h2>Recent notifications</h2></div><span>{notifications ? `${unreadCount} unread` : 'Unavailable'}</span></div>
          {notifications === null ? <p className="student-muted">Notifications are unavailable.</p>
            : recentNotifications.length ? <ul className="student-simple-list">{recentNotifications.map((notification) => <li key={notification.id}>
              <strong>{notification.title}</strong><span>{notification.message}</span><small>{formatDate(notification.createdAt)}{notification.read ? ' · Read' : ' · Unread'}</small>
            </li>)}</ul> : <p className="student-muted">You have no notifications.</p>}
        </article>
        <article className="panel student-panel student-wide-panel">
          <div className="student-panel-heading"><div><p className="eyebrow">COMPANY ROLES</p><h2>Jobs</h2></div><span>{jobsPage ? `${jobsPage.totalElements} total` : 'Unavailable'}</span></div>
          {jobsPage === null ? <p className="student-muted">Company jobs are unavailable.</p>
            : jobsPage.content.length ? <div className="student-job-list">{jobsPage.content.map((job) => {
              const jobApplications = applicationsByJob[job.id] || []
              const detailsExpanded = expandedJobId === job.id
              const applicationsExpanded = applicationsJobId === job.id
              const busy = updatingJobId !== null
              return <div className="recruiter-job-entry" key={job.id}>
                <div className="student-job">
                  <div><h3>{job.title}</h3><p>{job.location || 'Location not specified'}</p><small>{job.employmentType?.replaceAll('_', ' ') || 'Employment type'} · Created {formatDate(job.createdAt)}</small>
                    <small>{job.applicationDeadline ? `Deadline ${formatDate(job.applicationDeadline)}` : 'No deadline'} · {jobApplications.length} applications on this page</small></div>
                  <div className="recruiter-job-actions"><span className={`admin-status status-${job.jobStatus?.toLowerCase()}`}>{job.jobStatus}</span>
                    <button className="student-secondary-button" type="button" onClick={() => setExpandedJobId(detailsExpanded ? null : job.id)}>{detailsExpanded ? 'Hide details' : 'View details'}</button>
                    <button className="student-secondary-button" type="button" onClick={() => setApplicationsJobId(applicationsExpanded ? null : job.id)}>{applicationsExpanded ? 'Hide applications' : `View applications (${jobApplications.length})`}</button>
                    {job.jobStatus === 'DRAFT' ? <button className="admin-action-button verify-action" type="button" disabled={busy}
                      onClick={() => changeJobStatus(job, 'OPEN')}>{updatingJobId === job.id ? 'Saving…' : 'Publish'}</button> : null}
                    {job.jobStatus === 'OPEN' ? <button className="admin-action-button reject-action" type="button" disabled={busy}
                      onClick={() => changeJobStatus(job, 'CLOSED')}>{updatingJobId === job.id ? 'Saving…' : 'Close'}</button> : null}
                    {job.jobStatus !== 'CANCELLED' ? <button className="admin-action-button reject-action" type="button" disabled={busy}
                      onClick={() => changeJobStatus(job, 'CANCELLED')}>Cancel job</button> : null}
                  </div>
                </div>
                {detailsExpanded ? <div className="recruiter-job-expanded">
                  <p>{job.description}</p>
                  <span>Minimum CGPA: {job.minimumCgpa ?? 'Not specified'} · Graduation year: {job.graduationYear ?? 'Not specified'}</span>
                </div> : null}
                {applicationsExpanded ? <div className="recruiter-job-expanded">
                  <h3>Applications for this job</h3>
                  {applications === null ? <p className="student-muted">Applications could not be loaded.</p>
                    : jobApplications.length ? <ul className="student-simple-list">{jobApplications.map((application) => <li key={application.id}>
                      <strong>{application.studentFullName || `Student profile ${application.studentProfileId}`}</strong>
                      <span>{application.studentEmail || 'Email unavailable'}{application.department ? ` · ${application.department}` : ''}</span>
                      <span>Graduation year: {application.graduationYear ?? 'Not provided'} · CGPA: {application.cgpa ?? 'Not provided'} · {application.applicationStatus?.replaceAll('_', ' ')}</span>
                      {application.resumeAvailable ? <button className="student-secondary-button" type="button" onClick={async () => {
                        try {
                          const blob = await apiRequest(`/applications/${application.id}/resume`, { responseType: 'blob' })
                          const url = URL.createObjectURL(blob)
                          const anchor = document.createElement('a')
                          anchor.href = url
                          anchor.download = application.resumeFilename || 'resume.pdf'
                          anchor.click()
                          window.setTimeout(() => URL.revokeObjectURL(url), 1000)
                        } catch (downloadError) { setErrors((current) => [...current, downloadError.message || 'Resume download failed.']) }
                      }}>Download resume · {application.resumeFilename}</button> : <span>Resume unavailable</span>}
                      <small>Received {formatDate(application.appliedAt)}</small>
                      {availableApplicationStatuses(application.applicationStatus).length ? <div className="recruiter-job-actions">
                        <label>Update status <select aria-label={`New status for application ${application.id}`}
                          value={applicationStatusSelections[application.id] || ''}
                          onChange={(event) => setApplicationStatusSelections((current) => ({ ...current, [application.id]: event.target.value }))}>
                          <option value="">Select status</option>{availableApplicationStatuses(application.applicationStatus).map((status) =>
                            <option key={status} value={status}>{status.replaceAll('_', ' ')}</option>)}
                        </select></label>
                        <button className="student-secondary-button" type="button"
                          disabled={!applicationStatusSelections[application.id] || updatingApplicationId !== null}
                          onClick={() => changeApplicationStatus(application)}>
                          {updatingApplicationId === application.id ? 'Saving…' : 'Save status'}
                        </button>
                      </div> : <small>This application is in a final status.</small>}
                    </li>)}</ul> : <p className="student-muted">No applications have been submitted for this job.</p>}
                </div> : null}
              </div>
            })}</div> : <p className="student-muted">No jobs have been posted for your company.</p>}
          {jobsPage && jobsPage.totalPages > 1 ? <div className="admin-pagination recruiter-job-pagination">
            <span>Page {jobsPage.page + 1} of {jobsPage.totalPages}</span>
            <div className="pagination-controls"><button type="button" className="admin-page-button" disabled={jobsPage.first || isLoading} onClick={() => { setJobPage((value) => value - 1); setIsLoading(true) }}>Previous</button>
              <button type="button" className="admin-page-button" disabled={jobsPage.last || isLoading} onClick={() => { setJobPage((value) => value + 1); setIsLoading(true) }}>Next</button></div>
          </div> : null}
        </article>
        <article className="panel student-panel student-wide-panel">
          <div className="student-panel-heading"><div><p className="eyebrow">SCHEDULE</p><h2>Upcoming interviews</h2></div><span>For jobs on this page</span></div>
          {interviews === null ? <p className="student-muted">Interview information is unavailable.</p>
            : upcomingInterviews.length ? <ul className="student-simple-list">{upcomingInterviews.map((interview) => <li key={interview.id}>
              <strong>{interview.jobTitle || 'Company interview'} · {formatDate(interview.interviewDate)}</strong>
              <span>{interview.interviewMode?.replaceAll('_', ' ') || 'Interview'} · Application {interview.applicationId}</span>
              {interview.meetingLink ? <a href={interview.meetingLink} target="_blank" rel="noreferrer">Meeting link</a> : null}
              <span className="admin-row-actions"><button className="admin-action-button verify-action" type="button" disabled={updatingInterviewId !== null}
                onClick={() => updateInterviewStatus(interview, 'COMPLETED')}>{updatingInterviewId === interview.id ? 'Saving…' : 'Mark completed'}</button>
                <button className="admin-action-button reject-action" type="button" disabled={updatingInterviewId !== null}
                  onClick={() => updateInterviewStatus(interview, 'CANCELLED')}>Cancel</button></span>
            </li>)}</ul> : <p className="student-muted">No upcoming interviews for the jobs on this page.</p>}
          {interviewActionError ? <p className="student-inline-error" role="alert">{interviewActionError}</p> : null}
          {interviewActionMessage ? <p className="student-success" role="status">{interviewActionMessage}</p> : null}
        </article>
        <article className="panel student-panel student-wide-panel">
          <div className="student-panel-heading"><div><p className="eyebrow">INTERVIEW MANAGEMENT</p><h2>Schedule an interview</h2></div></div>
          <p className="student-muted">Choose an application for one of your company’s jobs. The server checks ownership when the interview is saved.</p>
          {interviewScheduleError ? <p className="student-inline-error" role="alert">{interviewScheduleError}</p> : null}
          {interviewScheduleMessage ? <p className="student-success" role="status">{interviewScheduleMessage}</p> : null}
          {applications === null ? <p className="student-muted">Applications are unavailable, so interviews cannot be scheduled right now.</p>
            : applications.length === 0 ? <p className="student-muted">Applications are needed before an interview can be scheduled.</p>
              : <form className="recruiter-job-form" onSubmit={scheduleInterview}>
                <label>Application <span>(required)</span><select name="applicationId" required value={interviewForm.applicationId}
                  aria-invalid={Boolean(interviewFormErrors.applicationId)} onChange={updateInterviewField}>
                  <option value="">Select an application</option>{applications.map((application) => <option key={application.id} value={application.id}>
                    {application.studentFullName || `Student ${application.studentProfileId}`} · {application.jobTitle || `Job ${application.jobId}`} · Application {application.id}
                  </option>)}
                </select>{interviewFormErrors.applicationId ? <small className="recruiter-form-error">{interviewFormErrors.applicationId}</small> : null}</label>
                <label>Date and time <span>(required, future)</span><input type="datetime-local" name="interviewDate" required value={interviewForm.interviewDate}
                  aria-invalid={Boolean(interviewFormErrors.interviewDate)} onChange={updateInterviewField} />
                  {interviewFormErrors.interviewDate ? <small className="recruiter-form-error">{interviewFormErrors.interviewDate}</small> : null}</label>
                <label>Mode <span>(required)</span><select name="interviewMode" required value={interviewForm.interviewMode}
                  aria-invalid={Boolean(interviewFormErrors.interviewMode)} onChange={updateInterviewField}>
                  <option value="">Select mode</option><option value="ONLINE">Online</option><option value="IN_PERSON">In person</option><option value="PHONE">Phone</option>
                </select>{interviewFormErrors.interviewMode ? <small className="recruiter-form-error">{interviewFormErrors.interviewMode}</small> : null}</label>
                <label>Meeting link <span>(optional)</span><input type="text" name="meetingLink" maxLength="2048" value={interviewForm.meetingLink}
                  aria-invalid={Boolean(interviewFormErrors.meetingLink)} onChange={updateInterviewField} />
                  {interviewFormErrors.meetingLink ? <small className="recruiter-form-error">{interviewFormErrors.meetingLink}</small> : null}</label>
                <label className="recruiter-job-description">Remarks <span>(optional)</span><textarea name="remarks" rows="3" value={interviewForm.remarks} onChange={updateInterviewField} /></label>
                <button className="button primary" type="submit" disabled={isSchedulingInterview || isLoading}>{isSchedulingInterview ? 'Scheduling…' : 'Schedule interview'}</button>
              </form>}
        </article>
      </section>
      </> : null}
    </>
  )
}
const dashboardFields = [
  ['totalStudents', 'Total students', 'Registered student accounts', 'violet', '◎'],
  ['totalRecruiters', 'Total recruiters', 'Onboarded recruiter accounts', 'blue', 'R'],
  ['totalCompanies', 'Total companies', 'Companies in HireTrack', 'green', '▣'],
  ['pendingCompanies', 'Pending companies', 'Awaiting verification', 'amber', '◷'],
  ['verifiedCompanies', 'Verified companies', 'Approved for hiring', 'green', '✓'],
  ['rejectedCompanies', 'Rejected companies', 'Not approved', 'amber', '×'],
  ['totalJobs', 'Total jobs', 'All job postings', 'violet', '▤'],
  ['openJobs', 'Open jobs', 'Currently open postings', 'blue', '↗'],
  ['totalApplications', 'Total applications', 'Student applications', 'green', '＋'],
  ['totalInterviews', 'Total interviews', 'Scheduled and recorded', 'amber', '▣'],
]

const dashboardFieldNames = dashboardFields.map(([field]) => field)

function isDashboardResponse(value) {
  return value && dashboardFieldNames.every((field) => Number.isFinite(value[field]) && value[field] >= 0)
}

export function AdminDashboard() {
  const { user } = useAuth()
  const [statistics, setStatistics] = useState(null)
  const [error, setError] = useState('')
  const [isLoading, setIsLoading] = useState(true)
  const [retryKey, setRetryKey] = useState(0)

  useEffect(() => {
    let active = true

    apiRequest('/admin/dashboard')
      .then((response) => {
        if (!isDashboardResponse(response)) {
          throw new Error('The dashboard response was incomplete. Please try again later.')
        }
        if (active) setStatistics(response)
      })
      .catch((requestError) => {
        if (active) setError(requestError.message || 'Dashboard statistics could not be loaded.')
      })
      .finally(() => {
        if (active) setIsLoading(false)
      })

    return () => { active = false }
  }, [retryKey])

  const hasNoActivity = statistics && dashboardFieldNames.every((field) => statistics[field] === 0)
  const metrics = statistics
    ? dashboardFields.map(([field, label, detail, tone, icon]) => ({
      label,
      value: statistics[field].toLocaleString(),
      detail,
      tone,
      icon,
    }))
    : []

  return (
    <>
      <PageHeader eyebrow="PLACEMENT OFFICE" title="Placement overview"
        description={`Welcome${user?.fullName ? `, ${user.fullName}` : ''}. Monitor campus activity across HireTrack.`}
        action={<span className="sample-label">ADMIN OVERVIEW</span>} />

      {isLoading ? (
        <section className="panel dashboard-state" role="status" aria-live="polite">
          <span className="state-indicator" /> Loading dashboard statistics…
        </section>
      ) : error ? (
        <section className="panel dashboard-state dashboard-error" role="alert">
          <div><strong>Dashboard unavailable</strong><p>{error}</p></div>
          <button className="button primary" type="button" onClick={() => {
            setError('')
            setIsLoading(true)
            setRetryKey((value) => value + 1)
          }}>Try again</button>
        </section>
      ) : (
        <>
          <section className="metric-grid" aria-label="Admin dashboard statistics">
            {metrics.map((metric) => <MetricCard key={metric.label} {...metric} />)}
          </section>
          <ComingSoonFeatures />
          {hasNoActivity ? (
            <section className="panel dashboard-state" aria-live="polite">
              No placement activity has been recorded yet. Statistics will update as HireTrack data is added.
            </section>
          ) : null}
        </>
      )}
    </>
  )
}
