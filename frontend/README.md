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
- **Signed in**: header **Sign in** → Keycloak (**OAuth 2.0 authorization code + PKCE S256**, `state`, `nonce` in `auth.js`) → `callback.html` token exchange → welcome banner → book/list/cancel with JWT. **Sign out** ends the OIDC session at Keycloak.

Full flow: [docs/oidc-pkce-login.md](../docs/oidc-pkce-login.md).

Demo users: `demo-alex` / `demo-blair`, password `demo` (see **Help** tab).

Build static assets: `npm run build` → `frontend/dist/` (serve behind a static host or copy into backend `static/` later).