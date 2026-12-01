# Appointment Scheduler Demo UI (frontend)

Vite dev server that proxies `/api` to the Spring Boot backend (port **8080**).

## Run

```bash
# Terminal 1 — API
cd ..
docker compose up -d
gradlew bootRun
# OIDC: docker compose --profile keycloak up -d  (see ../authorization-server/)
# optional: SPRING_PROFILES_ACTIVE=keycloak on the API

# Terminal 2 — UI
cd frontend
npm install
npm run dev
```

Open **http://localhost:5173**.

- **Guest**: book and list appointments (customer filter on the appointments tab).
- **Signed in**: header **Sign in** → Keycloak (PKCE via `callback.html`) → welcome banner → book scoped vehicles, list/cancel/reschedule with JWT.

Demo users: `demo-alex` / `demo-blair`, password `demo` (see **Help** tab).

Build static assets: `npm run build` → `frontend/dist/` (serve behind a static host or copy into backend `static/` later).