# Phase 1 architecture

The React frontend and Spring Boot backend are separate programs. The browser runs the frontend on port 5173. The REST backend runs on port 8080. During development, Vite forwards /api requests to the backend.

Backend packages are organized by responsibility:

- config — application settings such as security and CORS.
- controller — HTTP endpoints.
- service — business rules.
- repository — database access.
- entity — persistent database models.
- dto — request and response objects.
- security — authentication and authorization code.
- exception — consistent API error handling.

Database credentials are read from DB_URL, DB_USERNAME, and DB_PASSWORD. No database password is stored in the repository.