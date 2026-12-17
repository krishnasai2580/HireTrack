# API routes and access rules (current after Phase 2E)

This file was updated in Phase 2E because the original Phase 2D access notes described the pre-authentication, deny-all configuration. The current API uses stateless Bearer JWT authentication. See [phase-2e-authentication.md](phase-2e-authentication.md) for local secret setup and implementation details.

| Method | Path | Access |
| --- | --- | --- |
| GET | `/api/health` | Public |
| POST | `/api/auth/register` | Public; creates STUDENT only |
| POST | `/api/auth/login` | Public; returns an access token |
| GET | `/api/companies/verified` | Public; verified companies only |
| GET | `/api/companies/{companyId}` | Public; verified companies only |
| POST | `/api/companies` | ADMIN only |
| GET | `/api/jobs` | Public; OPEN jobs only |
| GET | `/api/jobs/{jobId}` | Public; OPEN jobs only |
| POST | `/api/jobs` | RECRUITER; company ownership checked |
| PATCH | `/api/jobs/{jobId}/status` | RECRUITER; company ownership checked |
| POST | `/api/students/me/profile` | STUDENT; own account |
| GET | `/api/students/me/profile` | STUDENT; own account |
| PUT | `/api/students/me/profile` | STUDENT; own account |
| POST | `/api/applications` | STUDENT; student profile comes from token identity |
| GET | `/api/applications/me` | STUDENT; own applications |
| GET | `/api/applications/job/{jobId}` | RECRUITER; job must belong to recruiter company |
| POST | `/api/interviews` | RECRUITER; application must belong to recruiter company |
| GET | `/api/interviews/application/{applicationId}` | Related STUDENT or owning RECRUITER |
| PATCH | `/api/interviews/{interviewId}/status` | RECRUITER; application must belong to recruiter company |
| GET | `/api/notifications/me` | Authenticated user; own notifications |
| GET | `/api/notifications/me/unread` | Authenticated user; own unread notifications |
| PATCH | `/api/notifications/{notificationId}/read` | Authenticated user; own notification |

Roles are not assigned through request data. Registration always creates a student. Recruiter and administrator accounts need controlled provisioning, and recruiter accounts require a recruiter profile linked to a company.

There are no public admin management routes. Company verification, account role/status management, company updates, general job edits, and application status changes are unavailable until their services and ownership rules are implemented. Database-backed authentication and ownership require MySQL; these checks have not been integration-tested against a live server.
