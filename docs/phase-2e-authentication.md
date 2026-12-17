# Phase 2E authentication setup

## Secret configuration

The backend requires `JWT_SECRET` at startup. It must be standard Base64 representing at least 32 cryptographically random bytes for HS256. `JWT_EXPIRATION_MS` defaults to 900000 milliseconds (15 minutes) and is limited to values from 60000 to 86400000 milliseconds. The example file contains placeholders only. Spring Boot does not load `.env` automatically, so set variables in the terminal that launches Maven or configure them privately in your IDE run configuration. Never paste the secret into chat, source files, logs, or version control.

In PowerShell, this creates a random key in the current terminal session without printing it:

```powershell
$keyBytes = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Fill($keyBytes)
$env:JWT_SECRET = [Convert]::ToBase64String($keyBytes)
$env:JWT_EXPIRATION_MS = '900000'
```

Keep the same `JWT_SECRET` value for the backend process that issues and verifies tokens. If you close the terminal, the process-scoped value is gone; generate a new one for local development or configure it privately in the IDE. Do not use `.env.example` directly as a real secret.

## Account provisioning and endpoint protections

Public registration creates only STUDENT accounts. Recruiter and administrator accounts are not creatable through public APIs. Provision them through a controlled database/admin process after identity checks; there is intentionally no public role-changing endpoint. A recruiter must also be assigned a recruiter profile and company before recruiter-only operations can succeed. Company verification changes and other admin operations are not implemented because their services do not exist yet.

The security filter chain permits unauthenticated access only to health, registration, login, verified company browsing, and open job browsing. Protected routes require a valid Bearer token and role checks. A filter reloads the account by the token's user ID and rejects tokens when the account is missing, inactive, or has a changed role. Services additionally compare the authenticated identity with the student/recruiter ownership relationship for profiles, applications, company jobs, interviews, and notifications.

Database-backed ownership checks and login require MySQL. They are unit-tested where possible but not integration-tested until the MySQL service is available.
