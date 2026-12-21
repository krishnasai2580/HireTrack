# HireTrack Frontend

## Vercel deployment

Configure the Vercel project with **Root Directory** `frontend`, build command
`npm run build`, and output directory `dist`. The checked-in `vercel.json`
proxies same-origin `/api/*` requests to the backend and serves `index.html`
for React Router routes after checking for real static files.

Before deploying, set this Vercel environment variable for Production (and
Preview if preview deployments should use the backend):

- `RENDER_BACKEND_URL` — the Render service's HTTPS origin only, for example
  `https://<your-render-service>.onrender.com`. Do not include `/api` or a
  trailing slash. Replace the example with the exact URL Render assigns; no
  Render hostname is hardcoded in this repository.

Set `FRONTEND_ORIGIN` on the Render service to the exact Vercel site origin,
such as `https://<your-project>.vercel.app` (scheme and host only, no path or
trailing slash). The backend retains its local development origins and adds
this configured origin to its CORS allowlist.

The browser continues to call relative `/api` URLs. The Vercel rewrite keeps
those browser requests same-origin; do not configure a frontend API secret or
put backend credentials in Vite variables.

## Docker deployment with Nginx

The frontend Docker image builds the Vite app with Node.js and serves the
resulting static files with Nginx. Nginx falls back to `index.html` for React
Router routes and proxies `/api/*` to the backend at runtime. Vercel's existing
configuration remains unchanged.

Build from the `frontend` directory:

```sh
docker build -t hiretrack-frontend .
```

Run locally, supplying the backend origin without an `/api` path:

```sh
docker run --rm -p 8080:8080 -e PORT=8080 -e BACKEND_URL="https://your-render-service.onrender.com" hiretrack-frontend
```

Replace the example backend origin with the exact URL assigned to your Render
service.

For a Docker hosting service configured from the repository root, use
`frontend` as the service root/build context and `Dockerfile` as the Dockerfile
path relative to that root. Set `BACKEND_URL` to the backend origin assigned by
the hosting provider. The container uses the platform-provided `PORT` value
and defaults to `8080` for local use. Do not include credentials or secrets in
`BACKEND_URL`; do not set backend secrets as frontend build arguments.
