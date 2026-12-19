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
