# Unified Service Scheduler — Keyloop Scenario A

Backend service for **resource-constrained** dealership appointments: every booking reserves a **qualified technician** and a **suitable service bay** for the **full job duration**, with real-time availability and transactional concurrency control.

**Role**: Senior Java backend submission (Spring Boot 3.5 · Java 21 · PostgreSQL · Flyway).

**Keyloop reviewers — start here:** open [`docs/submission/final-submission.html`](docs/submission/final-submission.html) (15-minute gate path, deliverables, form notes). Guest book works without login; list/cancel/reschedule need JWT (`customer_id` UUID).

## Repository layout

| Path | Purpose |
|------|---------|
| [`backend/`](backend/) | Spring Boot **resource server** (`src/`, Gradle, `Dockerfile`) |
| [`authorization-server/`](authorization-server/) | **OIDC / Keycloak** (realm import, standalone compose) |
| [`frontend/`](frontend/) | Vite demo UI (PKCE login, book, list) — see [frontend/README.md](frontend/README.md) |
| [`e2e/`](e2e/) | Business-journey E2E — [docs/e2e-user-flows.md](docs/e2e-user-flows.md), run: [docs/e2e-run.md](docs/e2e-run.md) |
| Performance tests (k6) | [docs/perf-run.md](docs/perf-run.md), [perf/](perf/) |
| **New agent chat** | Paste a prompt from [docs/NEW_CHAT_HANDOFF.md](docs/NEW_CHAT_HANDOFF.md) |
| [`specs/`](specs/) | Spec-driven design (source of truth for FR/tasks) |
| [`docs/submission/final-submission.html`](docs/submission/final-submission.html) | **Keyloop final package** (v1.0 compliance, deliverables) |
| [`docs/submission/`](docs/submission/index.html) | Submission index (SDD, traceability, video script) |
| [`docs/`](docs/) | SDD source, production notes |
| [`docs/architecture/`](docs/architecture/) | **Current architecture** — open [`index.html`](docs/architecture/index.html) |

Gradle wrappers at the **repo root** delegate to `backend/` (`./gradlew test`, `./gradlew bootRun`).

## Status

| Milestone | Scope | Artifact |
|-----------|--------|----------|
| **Design (current)** | Spec, plan, OpenAPI, tasks **T001–T118**, SDD + [Keyloop traceability](docs/keyloop-submission-positioning.md) | This repo |
| **Keyloop gate** | US1–US3 — book, availability, tests, README | [tasks.md](specs/001-unified-service-scheduler/tasks.md) through **T056** |
| **Senior signal** | Shop hours + turnover (FR-024/025) | Phase 13 **T099–T104** — [quickstart §11](specs/001-unified-service-scheduler/quickstart.md#scenario-11--shop-hours--turnover-p2-senior-slice), SDD [§4.4](docs/system-design.md#44-shop-hours-fr-024) |
| **Product P4** | Cancel, reschedule | Tasks **T062–T075** |

Implementation: after gate **T086**, work **one [business slice](specs/001-unified-service-scheduler/business-slices.md) (Sxx) per agent** → [tasks.md](specs/001-unified-service-scheduler/tasks.md) TEST then IMPL — [task-tracks.md](specs/001-unified-service-scheduler/task-tracks.md).

## Quick links

| Document | Purpose |
|----------|---------|
| [Architecture viewer](docs/architecture/index.html) | Interactive system map + PKCE login (Archify) |
| [System Design (HTML)](docs/submission/system-design.html) | **Keyloop Part 1** — print/PDF from browser |
| [Final submission package](docs/submission/final-submission.html) | Keyloop v1.0 compliance, deliverables, checklist |
| [Candidate brief (HTML)](docs/submission/candidate-brief.html) | Scenario choice, Part 2 decision, contact |
| [System Design (source)](docs/system-design.md) | Editable markdown mirror |
| [Submission positioning](docs/keyloop-submission-positioning.md) | What reviewers should notice |
| [Video script (HTML)](docs/submission/video-outline.html) | 5–10 minute recording outline |
| [User flows & edge cases](specs/001-unified-service-scheduler/user-flows-and-edge-cases.md) | Full journey catalog |
| [OpenAPI](specs/001-unified-service-scheduler/contracts/openapi.yaml) | REST contract |
| [Quickstart scenarios](specs/001-unified-service-scheduler/quickstart.md) | Manual acceptance (1–11) |
| [Production hardening](docs/production-hardening.md) | Assessment vs production auth |
| [Shop hours & turnover (FR-024/025)](specs/001-unified-service-scheduler/quickstart.md#scenario-11--shop-hours--turnover-p2-senior-slice) | `OpeningHoursIT` / `TurnoverBufferIT`; `scheduling.turnover-minutes` |

## Prerequisites

- **JDK 21** (Gradle toolchain uses 21 automatically)
- **Docker** (Postgres for `bootRun`; Testcontainers for `./gradlew test`)
- **curl** (or any HTTP client) for the examples below

## Build, run, and test

From a clean clone at the repository root:

```bash
# 1) Database (Flyway runs on app startup)
docker compose up -d

# 2) Run the API (default http://localhost:8080)
./gradlew bootRun
# Windows: gradlew.bat bootRun

# 3) Optional demo UI (proxies /api → API port)
cd frontend && npm install && npm run dev
# → http://localhost:5173 — walkthrough: docs/manual-demo.md
# If API is not on :8080: VITE_API_TARGET=http://localhost:8082 npm run dev
```

Defaults match [docker-compose.yml](docker-compose.yml) and [backend/src/main/resources/application.yml](backend/src/main/resources/application.yml):

| Setting | Default |
|---------|---------|
| JDBC URL | `jdbc:postgresql://localhost:5433/appointmentscheduler` (host port **5433** avoids clashing with a local Postgres on 5432) |
| DB user / password | `appointmentscheduler` / `appointmentscheduler` |
| HTTP port | `8080` |
| Turnover (`scheduling.turnover-minutes`) | `0` (adjacent slots allowed for Keyloop demos) |

**Health check** (app running):

```bash
curl -s http://localhost:8080/actuator/health
```

**Interactive API docs** (springdoc): [http://localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html)

**Automated tests** (no manual Postgres required — Testcontainers):

```bash
./gradlew test
# Windows: gradlew.bat test
```

CI uses the same command with **Spring Security `mockJwt()`**; Keycloak is optional via `docker compose --profile keycloak up -d` (see [T061](specs/001-unified-service-scheduler/tasks.md)).

### Optional JWT via Keycloak (T061)

```bash
docker compose --profile keycloak up -d
# Windows PowerShell:
$env:SPRING_PROFILES_ACTIVE="keycloak"
./gradlew bootRun
```

Realm import: [`authorization-server/realm/appointment-scheduler.json`](authorization-server/realm/appointment-scheduler.json) — details in [authorization-server/README.md](authorization-server/README.md).

Obtain a token (password grant for local demo only):

```bash
curl -s -X POST "http://localhost:8081/realms/appointment-scheduler/protocol/openid-connect/token" \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "grant_type=password" \
  -d "client_id=appointment-scheduler-api" \
  -d "username=demo-alex" \
  -d "password=demo"
```

Use `access_token` as `Authorization: Bearer …` on `POST /api/v1/appointments` (vehicle must belong to that customer).

**Structured JSON logs (T058):** `SPRING_PROFILES_ACTIVE=json` (Logstash encoder on stdout).

Full manual walkthrough: [quickstart.md](specs/001-unified-service-scheduler/quickstart.md).

## Demo UUIDs (frozen seed)

These IDs are loaded by Flyway `V2__demo_seed.sql` and mirrored in tests as [`DemoIds`](backend/src/test/java/com/appointmentscheduler/support/DemoIds.java). Use them in cURL and JWT scenarios.

| Entity | ID | Notes |
|--------|-----|--------|
| Dealership | `550e8400-e29b-41d4-a716-446655440010` | Keyloop Demo Dealership · `Europe/London` |
| Customer (Alex) | `550e8400-e29b-41d4-a716-446655440021` | `external_id`: `demo-alex` · contact: `+447700900021` (V6, not API id) |
| Customer (Blair) | `550e8400-e29b-41d4-a716-446655440022` | `external_id`: `demo-blair` · contact: `+447700900022` |
| Vehicle (Alex) | `550e8400-e29b-41d4-a716-446655440031` | VIN `1HGCM82633A004352` |
| Vehicle (Blair) | `550e8400-e29b-41d4-a716-446655440032` | VIN `1FTFW1ET5DFC10312` |
| Service type · Oil change | `550e8400-e29b-41d4-a716-446655440041` | 60 minutes |
| Service type · Diesel service | `550e8400-e29b-41d4-a716-446655440042` | 120 minutes |
| Technician Alpha | `550e8400-e29b-41d4-a716-446655440051` | Auto-assign tie-break: sorts before Beta |
| Technician Beta | `550e8400-e29b-41d4-a716-446655440052` | Also qualified for diesel |
| Service bay BAY-1 | `550e8400-e29b-41d4-a716-446655440061` | Tie-break before BAY-2 |
| Service bay BAY-2 | `550e8400-e29b-41d4-a716-446655440062` | |

## cURL quickstart (US1 + US2)

Base URL: `http://localhost:8080/api/v1`. Times are **UTC** ISO-8601. Pick a **future** `startTime` far from existing data (examples use 2030; tests use the same pattern).

**Shorthand** (bash):

```bash
BASE=http://localhost:8080/api/v1
DEALER=550e8400-e29b-41d4-a716-446655440010
OIL=550e8400-e29b-41d4-a716-446655440041
VEHICLE=550e8400-e29b-41d4-a716-446655440031
START=2030-06-15T10:00:00Z
FROM=2030-08-01T00:00:00Z
TO=2030-08-07T23:59:59Z
```

### 1) List availability slots (quickstart scenario 1)

```bash
curl -s -G "$BASE/dealerships/$DEALER/availability" \
  --data-urlencode "serviceTypeId=$OIL" \
  --data-urlencode "from=$FROM" \
  --data-urlencode "to=$TO"
```

### 2) Point check before booking (quickstart scenario 3)

```bash
curl -s -G "$BASE/dealerships/$DEALER/availability/check" \
  --data-urlencode "serviceTypeId=$OIL" \
  --data-urlencode "startTime=$START"
```

Expect `"bookable": true` when the slot is free.

### 3) Book with server auto-assign (quickstart scenario 1)

```bash
curl -s -X POST "$BASE/appointments" \
  -H "Content-Type: application/json" \
  -d "{
    \"vehicleId\": \"$VEHICLE\",
    \"serviceTypeId\": \"$OIL\",
    \"dealershipId\": \"$DEALER\",
    \"startTime\": \"$START\"
  }"
```

Expect **201** with assigned `technicianId` and `serviceBayId` (default **least_loaded** among free pairs; `random` or `lowest` via `scheduling.auto-assign-strategy`).

### 4) Idempotent retry (quickstart scenario 7)

```bash
curl -s -X POST "$BASE/appointments" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: demo-readme-book-1" \
  -d "{
    \"vehicleId\": \"$VEHICLE\",
    \"serviceTypeId\": \"$OIL\",
    \"dealershipId\": \"$DEALER\",
    \"startTime\": \"2030-06-15T11:00:00Z\"
  }"
```

Repeat the **same** request — expect **201** with the **same** appointment `id`, not a second row.

### 5) Conflict after a taken slot

Book the same `startTime` again (without idempotency key) — expect **409** with Problem Detail code `BOOKING_CONFLICT`.

### Optional explicit pair

```bash
curl -s -X POST "$BASE/appointments" \
  -H "Content-Type: application/json" \
  -d "{
    \"vehicleId\": \"$VEHICLE\",
    \"serviceTypeId\": \"$OIL\",
    \"dealershipId\": \"$DEALER\",
    \"startTime\": \"2030-06-15T12:00:00Z\",
    \"technicianId\": \"550e8400-e29b-41d4-a716-446655440051\",
    \"serviceBayId\": \"550e8400-e29b-41d4-a716-446655440061\"
  }"
```

### Cancel and reschedule (US6/US7 — quickstart 8–9)

After booking (`201`), note the `id` field:

```bash
APPT=<appointment-uuid-from-201-response>
curl -s "$BASE/appointments/$APPT"
curl -s -X POST "$BASE/appointments/$APPT/cancel"
curl -s -X POST "$BASE/appointments/$APPT/reschedule" \
  -H "Content-Type: application/json" \
  -d '{ "startTime": "2030-06-16T10:00:00Z" }'
```

Full edge scenarios: [quickstart.md](specs/001-unified-service-scheduler/quickstart.md) §8–9.

## Differentiators (why this is not “CRUD + calendar”)

- **`SchedulingPolicy`** — one rule engine for **GET availability** and **POST book** (eliminates drift).
- **Pessimistic locks + overlap query** in one transaction — documented trade-off vs DB exclusion constraints.
- **Half-open intervals** `[start, end)` with explicit adjacent vs overlap tests.
- **Shop realism**: opening hours (local timezone) + **15m turnover** (configurable to `0` for Keyloop-style adjacent demos).
- **Integrator hygiene**: RFC 7807 stable codes, optional `Idempotency-Key`, CI OpenAPI check.

## AI Collaboration Narrative

This submission was built with **Spec Kit** and **Cursor** as paired tools: humans own decisions; the agent owns mechanical consistency across artifacts.

1. **Specification first** — Keyloop Scenario A was captured in [`spec.md`](specs/001-unified-service-scheduler/spec.md) with explicit user stories, FRs, and grill/clarify sessions (UUID party id, half-open intervals, idempotency, guest book + JWT lifecycle ownership). Ambiguity stayed in the spec as answered questions instead of leaking into code comments.
2. **Plan and constitution** — [`plan.md`](specs/001-unified-service-scheduler/plan.md) and [`.specify/memory/constitution.md`](.specify/memory/constitution.md) fixed stack choices (Java 21, Flyway-only schema, Testcontainers CI, turnover default). [`data-model.md`](specs/001-unified-service-scheduler/data-model.md) and [`openapi.yaml`](specs/001-unified-service-scheduler/contracts/openapi.yaml) became the shared contract before implementation.
3. **Tasks and quality loop** — [`tasks.md`](specs/001-unified-service-scheduler/tasks.md) orders TEST → IMPL → VERIFY per user story. Work runs in small **sequence rows** ([`implementation-sequence.md`](specs/001-unified-service-scheduler/implementation-sequence.md)) with Gradle verify gates so booking and concurrency integration tests landed before availability drift could appear.
4. **Implementation rhythm** — Domain rules (`Overlap`, eligibility, `SchedulingPolicy`) were tested in isolation, then wired through application services and adapters. Cursor applied edits file-by-file against the OpenAPI contract and `DemoIds` constants shared with this README.
5. **What I verified manually** — AI drafts were checked against acceptance criteria (409 on concurrent POST, range limit 400, idempotency replay). Non-obvious trade-offs (pessimistic locking vs exclusion constraints, availability re-check on POST) live in [`docs/system-design.md`](docs/system-design.md), not only in chat logs.

For reviewers: clone → `docker compose up -d` → `gradlew bootRun` → run the **cURL quickstart** above, then `gradlew test` for automated proof of core logic (**SC-004** path).

## Author

**Tran Nhat Hoang** — Senior Java Backend Engineer · Keyloop Technical Assessment · Scenario A.

Submission (final): [docs/submission/final-submission.html](docs/submission/final-submission.html) · [index](docs/submission/index.html)

## License

Private submission repository for Keyloop technical assessment.