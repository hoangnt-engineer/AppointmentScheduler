# Run business-journey E2E

Journey catalog: [e2e-user-flows.md](e2e-user-flows.md). Tests live under [`e2e/`](../e2e/).

## Prerequisites

- Docker (Postgres)
- JDK 21
- Node 20+

## Stack (API journeys J1–J9)

Compose maps Postgres to host port **5433** (not 5432) so a system Postgres on 5432 does not block the stack. `application.yml` defaults to `localhost:5433`.

```powershell
# repo root
docker compose up -d
.\gradlew bootRun
```

If port **8080** is already in use, start the API on another port and point E2E at it:

```powershell
$env:SERVER_PORT="8082"
.\gradlew bootRun
cd e2e
$env:E2E_API_BASE="http://localhost:8082"
npm run test:api
```

Another terminal:

```powershell
cd e2e
npm ci
npm run test:api
```

`global-setup` waits for `GET http://localhost:8080/actuator/health`.

Optional env:

| Variable | Default | Purpose |
|----------|---------|---------|
| `E2E_API_BASE` | `http://localhost:8080` | API base URL |
| `E2E_RUN_ID` | timestamp | Idempotency key suffix (J5); also spreads slot picks across runs |

## Keycloak / OAuth (`@oauth`)

Covers: J4, `oauth-after-login-flows`, J9 JWT scope, U2–U4 (login + post-login list/book/cancel).

Dev realm enables **password grant** and user `demo-blair` / `demo` for headless JWT (local automation only).

```powershell
docker compose --profile keycloak up -d --force-recreate keycloak
$env:SPRING_PROFILES_ACTIVE="keycloak"
.\gradlew bootRun
```

```powershell
cd e2e
$env:E2E_KEYCLOAK="1"
npm run test:oauth
# or full suite:
npm run test:keycloak
```

Demo users: `demo-alex` / `demo`, `demo-blair` / `demo`.

Without `E2E_KEYCLOAK=1`, `@oauth` specs skip; J9 guest list still runs.

Signed-in demo UI lists appointments via JWT (`GET /api/v1/appointments` without `customerId`).

## UI journeys (U1–U4)

API must be up. Playwright starts the Vite demo UI (`frontend/` port 5173) unless `E2E_UI_WEB_SERVER` is set.

```powershell
cd e2e
npm run test:ui
```

U1 works with default API profile. U2–U4 need Keycloak + `E2E_KEYCLOAK=1` as above.

## Scripts

| Command | Scope |
|---------|--------|
| `npm test` | All Playwright projects |
| `npm run test:api` | `e2e/api/*.spec.ts` |
| `npm run test:ui` | `e2e/ui/*.spec.ts` |
| `npm run test:oauth` | Only `@oauth` (API + UI) with `E2E_KEYCLOAK=1` |
| `npm run test:keycloak` | Full suite with `E2E_KEYCLOAK=1` |

Gradle `./gradlew test` is unchanged — backend `*IT` stays in-process; E2E is additive HTTP black-box.