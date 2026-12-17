# HireTrack
<<<<<<< HEAD

HireTrack is a campus placement and recruitment platform. Phase 1 sets up a React website, a Java REST API, MySQL connection settings, and the first role-based screens.

## What each technology does

- React builds the pages from reusable components.
- Vite serves the frontend during development and creates the production bundle.
- React Router switches between pages without reloading the whole website.
- Java is the language used by the backend.
- Spring Boot starts the REST API and supplies the web framework.
- Spring Web handles HTTP endpoints such as the health check.
- Spring Data JPA is the planned layer for mapping Java models to database records.
- MySQL stores application data. The local server is currently optional for building the code, but required to run database-backed features.
- Spring Security provides the request-security framework. In this phase, only the health endpoint is public; other backend routes are denied until authentication is implemented.
- Validation will check incoming API data when those endpoints are added.
- Maven downloads Java dependencies, compiles the backend and packages it.
- Git records project history. The repository is initialized but no commit has been created.

## Project map

- frontend/ — React pages, reusable components, styles, Vite configuration and browser dependencies.
- frontend/src/pages/ — Login, Registration and Student, Recruiter and Admin dashboard screens.
- frontend/src/components/ — shared navigation, page heading and metric-card components.
- backend/src/main/java/com/hiretrack/ — the Spring Boot application and layered packages.
- backend/src/main/resources/application.properties — database URL and user settings sourced from environment variables.
- backend/src/test/java/ — a small test for the health response that does not need MySQL.
- database/schema.sql — creates the hiretrack_db schema only. It does not create or alter database users.
- docs/architecture.md — overview of the frontend/backend boundary and backend packages.

The backend packages separate responsibilities: config stores application settings; controller handles HTTP requests; service will hold business rules; repository will access stored data; entity will represent database records; dto will shape API input/output; security will hold authentication rules; and exception will standardize errors.

## Requirements

- Java 21
- Maven 3.10.3 or compatible
- Node.js 20.19+ (checked with Node.js 26.13.1 LTS)
- npm
- MySQL Server 8 for a live database connection

## Run the frontend

Open PowerShell in HireTrack/frontend. Install packages once, then start Vite:

    npm install
    npm run dev

Open the local URL printed by Vite, usually http://localhost:5173. Use the side navigation to view the Student, Recruiter and Placement Office dashboards. Login and Registration are also available from their links.

To create and check the production bundle:

    npm run build
    npm run lint

## Build the backend

Open PowerShell in HireTrack/backend. Set JAVA_HOME and call the supplied Maven executable:

    $env:JAVA_HOME = 'C:\Users\Krishna sai\Documents\Codex\.devtools\HireTrack\jdk-21\jdk-21.0.13.1+2'
    & 'C:\Users\Krishna sai\Documents\Codex\.devtools\HireTrack\maven\apache-maven-3.10.3\bin\mvn.cmd' clean verify

The backend build and the Phase 1 unit test do not require a running MySQL server. Starting the API requires MySQL to be running and the environment variables below to be set.

## Configure MySQL credentials

The backend reads DB_URL, DB_USERNAME and DB_PASSWORD. The URL defaults to jdbc:mysql://localhost:3306/hiretrack_db and the username defaults to hiretrack_app. DB_PASSWORD is required and has no default. Keep real credentials out of source code and commit history.

For a temporary PowerShell session, set the non-secret values and enter the password at the hidden prompt:

    $env:DB_URL = 'jdbc:mysql://localhost:3306/hiretrack_db'
    $env:DB_USERNAME = 'hiretrack_app'
    $secure = Read-Host 'Database password' -AsSecureString
    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try {
      $env:DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr)
    } finally {
      [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
    }

Then start the API from the backend folder:

    & 'C:\Users\Krishna sai\Documents\Codex\.devtools\HireTrack\maven\apache-maven-3.10.3\bin\mvn.cmd' spring-boot:run

If MySQL is stopped or the database/account has not been created, the API cannot connect. The Phase 1 build does not test the database connection.

## Phase 1 boundaries

The login and registration forms validate required browser fields but do not create accounts or authenticate users. Dashboard figures are sample content. The public /api/health endpoint reports that the backend process responds; it does not test MySQL connectivity. Authentication, real data and the placement workflows belong to later phases.
=======
HireTrack is a smart placement and recruitment management platform connecting students, graduates, recruiters, and administrators through a secure, centralized job application and campus recruitment system.
>>>>>>> origin/main
