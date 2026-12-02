# Authorization server (OIDC)

**Keycloak** issues access tokens for the demo UI and optional JWT booking flows. The **scheduler API** (`backend/`) is only an OAuth 2.0 **resource server** — it validates tokens; it does not host login or `/token`.

| Port | Service | Role |
|------|---------|------|
| **8081** | Keycloak (mapped from container 8080) | Authorization server + OIDC |
| **8080** | Spring Boot (`backend/`) | Resource server (API) |

## Run standalone

From repository root:

```bash
docker compose -f authorization-server/docker-compose.yml up -d
```

Admin console: **http://localhost:8081** (user `admin` / `admin` in dev import).

## Run with full stack

```bash
docker compose --profile keycloak up -d    # Postgres + Keycloak
cd .. && gradlew bootRun                   # API with default profile, or keycloak profile
```

API with JWT validation:

```bash
# Windows PowerShell
$env:SPRING_PROFILES_ACTIVE="keycloak"
gradlew bootRun
```

Uses `backend/src/main/resources/application-keycloak.yml` (`issuer-uri`, audience).

## Realm layout

| Asset | Purpose |
|-------|---------|
| [`realm/appointment-scheduler.json`](realm/appointment-scheduler.json) | Realm import: client `appointment-scheduler-api`, scopes `scheduling:book` / `scheduling:admin`, demo user `demo-alex` |

Redirect URIs include Swagger (`:8080`) and the Vite UI (`:5173`). Supported login flows (OAuth 2.0 / OIDC):

| Flow | Client | Notes |
|------|--------|--------|
| **Authorization code + PKCE (S256)** | Demo UI, Swagger | Required for public clients (`pkce.code.challenge.required`) |
| **Resource owner password** | cURL, E2E only | `directAccessGrantsEnabled` — not for browsers |

See [`docs/oidc-pkce-login.md`](../docs/oidc-pkce-login.md) and [`frontend/README.md`](../frontend/README.md).

**E2E automation (dev only):** realm import sets `directAccessGrantsEnabled` on `appointment-scheduler-api` and user `demo-blair` so [`e2e/support/auth.ts`](../e2e/support/auth.ts) can fetch tokens. Recreate Keycloak after realm edits (`docker compose --profile keycloak up -d --force-recreate keycloak`).

## Production note

Run Keycloak (or another IdP) as its **own deployment**; point the API at `spring.security.oauth2.resourceserver.jwt.issuer-uri`. Do not colocate the authorization server inside the Spring Boot `backend/` artifact.