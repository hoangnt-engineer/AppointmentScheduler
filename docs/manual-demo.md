# Manual demo — book appointments in the browser

Quick walkthrough for the **demo UI** (`frontend/`) against a local API. Use this for guest booking, availability, cancel, and (optional) Keycloak sign-in.

## What you need running

| Piece | URL | Notes |
|-------|-----|--------|
| **Demo UI** | [http://localhost:5173](http://localhost:5173) | Vite dev server |
| **API** | [http://localhost:8082](http://localhost:8082) | Spring Boot; UI proxies `/api` and `/actuator` here |
| **Postgres** | `localhost:5433` | `docker compose up -d` |
| **Keycloak** (sign-in only) | [http://localhost:8081](http://localhost:8081) | `docker compose --profile keycloak up -d` |

On this machine **port 8080** may already be used by another program — the API uses **8082** instead.

### Start everything (PowerShell, repo root)

```powershell
docker compose up -d
docker compose --profile keycloak up -d

$env:SPRING_PROFILES_ACTIVE = "keycloak"
$env:SERVER_PORT = "8082"
$env:DB_URL = "jdbc:postgresql://localhost:5433/appointmentscheduler"
$env:DB_USER = "appointmentscheduler"
$env:DB_PASSWORD = "appointmentscheduler"
.\gradlew bootRun
```

Second terminal:

```powershell
cd frontend
$env:VITE_API_TARGET = "http://localhost:8082"
npm run dev
```

Open **http://localhost:5173**. API health (direct): **http://localhost:8082/actuator/health**. Swagger: **http://localhost:8082/swagger-ui.html**.

---

## Demo UI tabs

### 1. Book (guest — no login)

1. Stay on **Book**.
2. Pick **Alex** or **Blair** vehicle and **Oil change**.
3. **Load slots** — picks a slot from dealership availability.
4. **Book** — expect JSON with `"id"` and `CONFIRMED`.

This matches journey **U1**: guest book after availability.

### 2. Appointments (guest list)

1. Open **Appointments**.
2. **Refresh list** — uses `customerId` from the selected vehicle (guest path).

Switch vehicle dropdown to see Alex vs Blair rows.

### 3. Auth + signed-in flow

Requires API **`keycloak`** profile and Keycloak on **8081**.

| User | Password | Customer |
|------|----------|----------|
| `demo-alex` | `demo` | Alex |
| `demo-blair` | `demo` | Blair |

1. **Auth** → **Sign in with Keycloak** (redirect to Keycloak, then back).
2. Status should show **Signed in**.
3. **Book** as Alex (use Alex vehicle) → **Book**.
4. **Appointments** → **Refresh list** — list uses your **JWT** (no `customerId` in the URL); you see **your** appointments only.
5. **Cancel** on a row → status **CANCELLED**.

If sign-in fails: check Keycloak at http://localhost:8081 and that `SPRING_PROFILES_ACTIVE=keycloak` is set on the API.

### 4. API docs (optional)

While the API runs: [http://localhost:8082/swagger-ui.html](http://localhost:8082/swagger-ui.html) for REST try-it-out without the UI.

---

## Smoke checks

| Check | Expected |
|-------|----------|
| UI loads | Tabs Book / Appointments / Auth |
| Guest book | 201-style success in **Book result** |
| Guest list | At least one row after refresh |
| Signed-in list | After Alex login, Blair’s vehicle alone does not show Alex’s JWT-scoped rows |
| Cancel | Row shows **CANCELLED** |

---

## Stop

```powershell
# Ctrl+C in API and UI terminals
docker compose --profile keycloak down   # optional: stop Keycloak too
docker compose down                      # stops Postgres (data kept in volume)
```

Automated journeys: [e2e-run.md](e2e-run.md).