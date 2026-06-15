# frontend

React + TypeScript single-page app. Authenticates against auth-service using the **OAuth2
Authorization Code + PKCE** flow via `oidc-client-ts`, with silent token renewal, then calls the
platform through the gateway.

- **Dev server:** `5173` (Vite) · **Production:** static assets served by nginx (see `Dockerfile`)
- **Stack:** React 18, TypeScript, Vite, `oidc-client-ts`, TanStack Query, React Router, React Hook
  Form + Zod, Tailwind

## Auth flow

- Login redirects to auth-service `/oauth2/authorize` with a PKCE challenge.
- The callback exchanges the code for tokens (no client secret — public client).
- Access tokens are refreshed silently via a hidden `prompt=none` iframe (`/silent-renew`).
- Authenticated API calls go through the gateway at `VITE_GATEWAY_URL`.

## Environment variables

All optional — sensible localhost defaults are baked in (`src/config.ts`). Set via `.env` /
`.env.local` for other environments.

| Variable | Default | Description |
|----------|---------|-------------|
| `VITE_GATEWAY_URL` | `http://localhost:8080` | Gateway base URL for API calls |
| `VITE_OIDC_AUTHORITY` | `http://localhost:9000` | auth-service issuer |
| `VITE_OIDC_CLIENT_ID` | `securebank-spa` | Public OAuth client id |
| `VITE_OIDC_REDIRECT_URI` | `http://localhost:5173/callback` | OAuth redirect URI |

## Run locally

```bash
# requires the gateway + auth-service running (e.g. via docker compose + the services)
cd frontend
npm ci
npm run dev
# open http://localhost:5173
```

## Run tests

```bash
cd frontend
npm test            # Vitest + React Testing Library
npm run lint        # ESLint
npm run typecheck   # tsc --noEmit
npm run build       # type-check + production build
```
