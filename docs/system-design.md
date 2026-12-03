# System Design Document — Unified Service Scheduler (Keyloop Scenario A)

> **Final submission package:** [`submission/final-submission.html`](./submission/final-submission.html) (Keyloop v1.0 compliance).
>
> **Submission copy (HTML):** open [`submission/system-design.html`](./submission/system-design.html) in a browser and use Print → Save as PDF.

## Document control

| Field | Value |
|-------|--------|
| **Document type** | System Design Document (SDD) — Keyloop Part 1 |
| **Product** | Unified Service Scheduler — Scenario A |
| **Repository** | AppointmentScheduler |
| **Author** | Tran Nhat Hoang |
| **Brief version** | Keyloop Technical Assessment v1.0 (01/01/2025) |
| **SDD version** | 1.0 (final submission, Dec 2026) |
| **Status** | Design-complete; implementation per [tasks.md](../specs/001-unified-service-scheduler/tasks.md) |
| **Normative requirements** | [spec.md](../specs/001-unified-service-scheduler/spec.md) |
| **API contract** | [openapi.yaml](../specs/001-unified-service-scheduler/contracts/openapi.yaml) |
| **Audience** | Keyloop reviewers, integrators, maintainers |

This SDD is the **assumption and design authority** for items deferred from the feature spec (constitution P-4). It does not duplicate every FR; traceability lives in [submission/requirements-traceability.html](./submission/requirements-traceability.html).

## Executive summary

The system is a **single Spring Boot resource server** backed by **PostgreSQL 16**, implementing dealership **service appointment booking** when both a **technician** and **service bay** must be free for the **full job duration** (Keyloop Scenario A).

- **Core guarantee:** one `CONFIRMED` appointment per overlapping use of each resource; concurrent books resolve to **one 201** and **409** `BOOKING_CONFLICT` (FR-009, SC-006).
- **Rule consistency:** availability GETs and book POST share **`SchedulingPolicy`** so checks cannot drift from commits (FR-010a).
- **Architecture:** hexagonal / Clean Architecture in one bounded context (`com.appointmentscheduler.scheduling`); CQRS-lite read vs write paths on the same database.
- **Auth model:** **guest** book and availability (FR-011a); **JWT** with `customer_id` (party UUID) for list, GET, cancel, and reschedule (ownership enforcement).
- **Evidence:** `./gradlew test` (Testcontainers), optional Playwright **J1–J15** and k6 **P2/P4** with SQL overlap audit.

Extensions (opening hours, turnover, cancel/reschedule, OAuth demo UI, k6) demonstrate senior depth **without** changing the three Keyloop gate bullets (§8).

---

## 1. Problem and goals

Dealership service booking fails when **technician** and **bay** are double-booked, when the tech lacks skills, or when the bay cannot run the service type. Scenario A requires:

1. Resource-constrained booking for vehicle + service type + dealership + start time.
2. **Real-time availability** with the **same rules** as booking.
3. A **persistent** appointment linking customer, vehicle, technician, and bay.

**Non-goals for assessment minimum**: DMS, payments, waitlists, customer UI, shop-floor statuses beyond `CONFIRMED` / `CANCELLED`.

**Senior-engineer extensions in this repo** (shop realism, still backend-only): **opening hours**, **turnover buffer**, production **security notes**, **observability**, **CI contract tests** — see §8 and [production-hardening.md](./production-hardening.md).

### 1.1 Keyloop Scenario A — core requirement traceability

| # | Keyloop brief (v1.0) | Requirement | Primary API | Domain / application | Proof (tasks) |
|---|----------------------|-------------|-------------|----------------------|---------------|
| 1 | Resource constrained booking | Vehicle + service type + dealership + start; qualified **technician** and **bay** for full job | `POST /appointments` | `BookAppointmentService`, `ResourcePairResolver`, `SchedulingPolicy` | T026, T041; FR-001–005 |
| 2 | Real-time availability check | Both resources free for **entire** duration; same rules as confirm | `GET …/availability`, `GET …/check` | `FindAvailabilityService` → **`SchedulingPolicy` only** | T049; FR-010; stale → **409** on book |
| 3 | Confirmed appointment record | Persist customer, vehicle, technician, service bay | (response + DB) | `appointment` row | T026 **SC-001**; data-model § appointment |

**Keyloop gate** = rows above through **T056** (excludes FR-024/025 at gate — see §8).

### 1.2 Documented assumptions (ambiguous requirements)

| Topic | Assumption | Rationale |
|-------|------------|-----------|
| Time model | UTC; half-open `[start, end)` | Unambiguous overlap |
| Customer identity | Party **UUID**; guest book OK; JWT required for lifecycle APIs | FR-006a, FR-011a; §4.5 |
| **Booking resource management** | Each **CONFIRMED** appointment reserves **one technician and one service bay** for the full half-open interval `[start, end)` (plus **turnover** on that resource when FR-025 > 0). **Eligibility:** tech holds all skills for the service type; bay supports the type; both belong to the dealership. **Assignment:** client sends **both** `technicianId` and `serviceBayId` or **neither** — server auto-assigns an eligible free pair; **exactly one** id is rejected. Default auto-assign **`least_loaded`** among free pairs (`lowest` UUID sort in gate tests). **Concurrency:** booking locks **both** resource rows `FOR UPDATE` in **ascending id order**, re-runs overlap inside the transaction; only **CONFIRMED** blocks scheduling; **CANCELLED** frees the slot (reschedule = new interval, same lock path). | FR-001–005, FR-007–009, FR-018; spec clarify; §3.2, §4.0–4.2 |
| Availability vs book | GET advisory; POST re-validates under lock | Real-time without stale guarantee |
| Extensions | E2E, k6, cancel — beyond three bullets | Senior signal |

HTML submission copy: [submission/system-design.html](./submission/system-design.html) §1.2.

### 1.3 Terms and abbreviations

| Term | Meaning |
|------|---------|
| **Half-open interval** | `[start, end)` — touch at `end` does not overlap next slot start |
| **Party id** | Opaque customer UUID in API/JWT — not phone or email (V6 contacts are separate) |
| **Advisory availability** | GET may be stale by the time POST runs; POST re-validates under lock |
| **Keyloop gate** | Minimum Scenario A scope through task **T056** (excludes FR-024/025 at gate) |
| **SchedulingPolicy** | Single application module applying eligibility, hours, turnover, overlap |
| **TechnicianBayPair** | Coupled assignment unit for dual-resource booking and availability |
| **Problem Details** | RFC 7807 JSON errors with stable machine `code` |

---

## 2. Context

```mermaid
flowchart LR
  C[Clients · cURL OpenAPI IT Demo UI]
  API[Spring Boot API]
  PG[(PostgreSQL 16 · Flyway)]
  KC[Keycloak profile]
  C -->|REST /api/v1| API
  API -->|JPA| PG
  KC -. Bearer JWT .-> API
  C -. guest .-> GB[book + availability]
  C -. JWT .-> LC[list · GET · cancel · reschedule]
```

| Path | Operations | Auth |
|------|------------|------|
| **Guest (gate)** | Availability, check, POST book | None — **15 min reviewer path** |
| **JWT (extension)** | List, GET by id, cancel, reschedule | Bearer `customer_id` = party UUID |

**Interactive diagrams** (monorepo + demo UI login): [architecture/index.html](./architecture/index.html) · [backend-context-map.html](./architecture/backend-context-map.html). Styled HTML: [submission/system-design.html](./submission/system-design.html) §2.

- Single deployable **scheduling bounded context** (`com.appointmentscheduler.scheduling`).
- UTC instants in API and DB; dealership **IANA timezone** for open/close rules (FR-024).

### 2.1 Architecture diagram (submission)

**Interactive (recommended):** [backend-context-map.html](./architecture/backend-context-map.html) — guest vs JWT path animation, click-through notes. Hub: [architecture/index.html](./architecture/index.html). Static view for PDF/export below:

```mermaid
flowchart TB
  subgraph L1 [Clients — stub or optional]
    CURL[cURL / quickstart]
    IT[Integration tests]
    OAI[OpenAPI contract]
    UI[Demo UI + PKCE]
  end

  subgraph L2 [Edge — production pattern]
    GW[API gateway · 429]
  end

  subgraph L3 [OIDC — Keycloak profile]
    KC[Keycloak realm]
  end

  subgraph BC [Spring Boot — scheduling bounded context]
    direction TB
    subgraph L4 [adapter.in.web]
      WEB[REST controllers · RFC 7807]
    end
    subgraph L5 [application]
      SVC[Book · Cancel · Availability services]
      POL[SchedulingPolicy]
      ACP[AppointmentCallerPolicy]
      CR[CustomerResolver]
    end
    subgraph L6 [domain]
      DOM[Overlap · Eligibility · ShopHours]
    end
    subgraph L7 [adapter.out.persistence]
      JPA[JPA repositories · entities]
    end
    WEB --> SVC
    SVC --> POL
    SVC --> ACP
    SVC --> CR
    POL --> DOM
    SVC --> JPA
  end

  subgraph L8 [Database]
    PG[(PostgreSQL 16 · Flyway V6)]
  end

  subgraph L9 [Observability — cross-cutting]
    ACT[Actuator health / readiness]
    MET[Micrometer · booking.conflicts]
    LOG[Structured JSON logs]
  end

  CURL --> GW
  IT -. IT bypass .-> WEB
  OAI -. contract .-> WEB
  UI --> GW
  UI -. PKCE .-> KC
  GW --> WEB
  JPA --> PG
  WEB --> ACT
  SVC --> MET
  WEB --> LOG
  KC -. Bearer JWT .-> WEB
```

Package names: [code-layout.md](./code-layout.md).

### 2.2 Component roles

| Component | Role |
|-----------|------|
| **REST controllers** (`adapter.in.web`) | HTTP boundary: validate DTOs, map Problem Details, security filters, idempotency headers. |
| **`FindAvailabilityService`** | Read path: enumerate or check slots; **no** transaction locks. |
| **`BookAppointmentService`** | Write path: single TX — policy, locks, overlap, insert, metrics. |
| **`SchedulingPolicy`** | Single rule module: eligibility, shop hours, turnover, overlap — shared by check and book (FR-010a). |
| **Domain** (`ServiceInterval`, `EligibilityRules`, …) | Pure Java; unit-tested without Spring. |
| **`adapter.out.persistence`** | JPA repositories, entities, `FOR UPDATE` lock queries. |
| **PostgreSQL** | System of record; partial indexes + `EXCLUDE` on technician/bay for `CONFIRMED` rows. |
| **Idempotency store** | Request fingerprint + response replay (24h). |
| **Actuator / Micrometer** | Health for orchestration; `booking.conflicts` for contention signals. |
| **Keycloak** (profile) | OIDC + PKCE demo; JWT ownership on lifecycle APIs; guest book without login. |
| **Demo UI / cURL** | Client **stub** for Part 2 — proves API without mandating a product frontend. |

### 2.3 Deployment context (local / CI)

| Environment | Components | Notes |
|-------------|------------|--------|
| **Reviewer laptop** | `docker compose up -d` → Postgres `:5433`; `./gradlew bootRun` → API `:8080` | JDBC in README; Flyway on startup |
| **CI (GitHub Actions)** | Testcontainers Postgres; `mockJwt` security profile | No Keycloak required for gate |
| **Shop demo** | Compose `keycloak` profile; demo UI `:5173` | [oidc-pkce-login.html](./submission/oidc-pkce-login.html) |
| **Production pattern** | API behind gateway (rate limit **429**); OIDC at edge | [gateway-rate-limit.md](./gateway-rate-limit.md) |

---

## 3. Architecture

### 3.1 Layering (Clean Architecture, proportional)

| Layer | Responsibility |
|--------|----------------|
| **domain** | `ServiceInterval`, `TechnicianBayPair`, `IntervalOverlap`, `EligibilityRules`, `ShopHours` — pure Java, no Spring |
| **application** | **Query:** `FindAvailabilityService` · **Command:** `BookAppointmentService` (+ `CustomerResolver`, `IdempotencyService`) · **Shared:** `SchedulingPolicy` |
| **adapter.in.web** | REST, RFC 7807, DTOs, security |
| **adapter.out.persistence** | JPA entities, repositories, Flyway |

**Anti-drift rule**: Availability and booking **must** call the same `SchedulingPolicy` (FR-010a).

### 3.1a CQRS-lite (same database, one deployable)

- **Read path** — `FindAvailabilityService` (availability GETs): no locks; calls `SchedulingPolicy` for eligibility + overlap reads.
- **Write path** — `BookAppointmentService` (POST): full plan transaction; **re-runs** policy then locks + overlap query + insert.

This split maps directly to Keyloop **#2** (check) vs **#1/#3** (book + record) without separate microservices.

### 3.2 Key design choice: pessimistic locks + overlap query

- **Application**: overlap verified **inside** the transaction after `FOR UPDATE` on technician and bay rows (ascending UUID order).
- **Database**: PostgreSQL **partial exclusion** on technician and bay (`V4__resource_exclusion_constraints.sql`) — defense in depth; maps to **409** at the API via `DataIntegrityViolationException` handling.

### 3.3 Booking transaction (summary)

See [plan.md](../specs/001-unified-service-scheduler/plan.md) — validate → resolve customer → compute `[start,end)` → resolve pair → lock resources → overlap query → insert → idempotency record.

### 3.4 Data flows

#### Availability range (read)

```mermaid
sequenceDiagram
  participant C as Client
  participant W as REST adapter
  participant F as FindAvailabilityService
  participant P as SchedulingPolicy
  participant R as Repositories read only

  C->>W: GET /dealerships/{id}/availability
  W->>F: query range
  F->>R: load reference data hours resources
  F->>P: eligible free intervals per candidate start
  P-->>F: slot DTOs
  F-->>W: list
  W-->>C: 200 JSON
```

No row locks; response is **advisory**. Another client may book before POST completes.

#### Book (write)

```mermaid
sequenceDiagram
  participant C as Client
  participant W as REST adapter
  participant B as BookAppointmentService
  participant P as SchedulingPolicy
  participant DB as PostgreSQL

  C->>W: POST /appointments
  W->>B: command plus optional Idempotency-Key
  B->>P: validate plan same rules as GET
  B->>DB: FOR UPDATE technician and bay ordered
  B->>P: overlap check CONFIRMED
  B->>DB: INSERT appointment
  B-->>W: 201 or 409
  W-->>C: Problem Details if conflict
```

#### Concurrent books (same pair / slot)

Two POSTs enter separate transactions; second blocks on lock then fails overlap → **409** and increments `booking.conflicts`. Idempotent retry with same key + body returns original **201** without a second row.

### 3.5 Architecture decisions (summary)

| ID | Decision | Alternatives considered | Rationale |
|----|----------|-------------------------|-----------|
| **AD-1** | Pessimistic `FOR UPDATE` + overlap query in one TX | Optimistic locking, serializable isolation only | Clear **409** for integrators; matches dealership contention story |
| **AD-2** | Single `SchedulingPolicy` for read and write | Separate “availability engine” | Prevents FR-010a drift between check and book |
| **AD-3** | PostgreSQL partial **EXCLUDE** (V4) | Application-only checks | Defense in depth if lock path bypassed |
| **AD-4** | UUID PKs + ascending lock order on resources | Natural keys, random lock order | Avoid deadlock; stable demo seed |
| **AD-5** | Idempotency replay **only after 201** | Replay 409 bodies | Safe retries on flaky networks |
| **AD-6** | JWT required for lifecycle; anonymous book | Phone-as-id, query-param list | Integrator party model; OAuth ownership story |

Detail and research notes: [plan.md](../specs/001-unified-service-scheduler/plan.md), [research.md](../specs/001-unified-service-scheduler/research.md).

---

## 4. Domain rules

### 4.0 Value types (dual-resource model)

| Type | Role |
|------|------|
| **`ServiceInterval`** | Immutable `[start, end)` for a service type duration (FR-002); used in overlap and availability |
| **`TechnicianBayPair`** | Coupled assignment (technicianId + serviceBayId); auto-assign or explicit per FR-001 |

SchedulingPolicy and overlap logic operate on **`ServiceInterval`** + **`TechnicianBayPair`** so “both resources for full duration” is one concept in code and tests.

### 4.1 Intervals

Half-open **`[start, end)`**. Interior overlap forbidden on technician and bay for `CONFIRMED` appointments.

**Turnover buffer** (FR-025, **P2 — after Keyloop gate**): Effective busy window on each resource is **`[start, end + turnover)`** via `scheduling.turnover-minutes`. **Keyloop gate / CI** (`application-test.yml`): default **0** — adjacent `[start, end)` touch allowed. **Shop-impress** (Phase 13): default **15** minutes. Not enforced before **T056**.

### 4.2 Eligibility

- Technician: same dealership, holds **all** skills required by service type.
- Bay: same dealership, **supports** service type in reference data.
- Vehicle: belongs to requested dealership.

### 4.3 Auto-assign

Production-style default **`least_loaded`** among eligible free pairs (`scheduling.auto-assign-strategy`); **`random`** (seeded per slot start for stable GET grids) and **`lowest`** (UUID sort) for demos and tests (`application-test.yml` → `lowest`).

### 4.4 Shop hours (FR-024)

Weekly **local** open/close per dealership (`dealership_opening_hours`). A candidate slot is valid only if **entire** `[start, end)` lies within open windows when expressed in `dealership.timezone` (handles DST via `ZonedDateTime`).

### 4.5 Customer identity and resolution (FR-006a)

**Party id (integrator model):** REST `customerId` and JWT claim `customer_id` are the **customer UUID** (opaque party id), aligned with DMS/CDP and spec P-2 — not phone or email.

**Contact attributes:** `customer.phone_number` and `customer.email` (Flyway V6) hold demo contact data for SMS/email channels. They are **not** exposed as `customerId` on appointments; lookup by phone remains a future customer-service API if needed.

**Resolution order (book):** JWT `customer_id` → optional body `customerId` (UUID) → vehicle owner. Mismatch → reject. Anonymous **POST book** remains allowed (FR-011a).

**List / GET / cancel / reschedule:** require `Authorization: Bearer` with JWT claim `customer_id` equal to the appointment’s `customer_id`; otherwise **403** `ACCESS_DENIED`.

---

## 5. API and errors

Base path **`/api/v1`**. Contract: [openapi.yaml](../specs/001-unified-service-scheduler/contracts/openapi.yaml). Errors: **RFC 7807** `application/problem+json` with stable `code` (FR-011).

### 5.1 Resource groups

| Group | Representative endpoints | Auth |
|-------|---------------------------|------|
| **Catalog** | `GET /dealerships/{id}`, `GET …/service-types` | Anonymous |
| **Availability** | `GET …/availability`, `GET …/availability/check` | Anonymous |
| **Booking** | `POST /appointments` | Guest or Bearer (customer resolution §4.5) |
| **Lifecycle** | `GET /appointments`, `GET /appointments/{id}`, `POST …/cancel`, `PATCH` reschedule | **Bearer JWT** — owner `customer_id` |
| **Admin (stub)** | `POST/PUT/DELETE /api/v1/admin/...` | Out of Scenario A gate; no persistence |

### 5.2 Idempotency and validation

- **`Idempotency-Key`** on book (optional on cancel): 24h retention; **SHA-256** fingerprint of normalized body; **201** replay only after prior success (never replay **409**).
- **Availability range:** max **31 days** (P-3); no hard cap on slot count — short ranges in README/video.
- **Stale check:** `GET …/check` = true does **not** guarantee book success; race → **409**.

### 5.3 Representative Problem Detail codes

| HTTP | `code` (sample) | When |
|------|-----------------|------|
| 400 | validation errors | DTO / business rule at boundary |
| 401 | unauthorized | Missing/invalid JWT on protected route |
| 403 | `ACCESS_DENIED` | JWT `customer_id` ≠ appointment owner |
| 409 | `BOOKING_CONFLICT` | Overlap on technician or bay |
| 409 | `IDEMPOTENCY_KEY_REUSED` | Same key, different body |
| 503 | (configured) | Lock wait timeout (T079) |

### 5.4 Security summary

| Operation | Authentication | Authorization |
|-----------|----------------|---------------|
| Book, availability | Optional Bearer | Policy + vehicle/customer resolution |
| List, GET, cancel, reschedule | Required Bearer | `AppointmentCallerPolicy` |
| Invalid JWT | — | **401** (resource server) |

Production checklist: [production-hardening.md](./production-hardening.md). Demo PKCE: [submission/oidc-pkce-login.html](./submission/oidc-pkce-login.html).

---

## 6. Data model

PostgreSQL **16**, **Flyway**, **UUID** primary keys. Normative field list: [data-model.md](../specs/001-unified-service-scheduler/data-model.md).

### 6.1 Core entities (logical)

| Entity | Purpose |
|--------|---------|
| `dealership` | Tenant root; IANA `timezone` for shop hours |
| `customer`, `vehicle` | Party and asset; appointment links both |
| `technician`, `service_bay` | Bookable resources; skills / capabilities |
| `service_type` | Duration and required skills |
| `appointment` | CONFIRMED or CANCELLED; tech + bay + interval |
| `appointment_idempotency` | Key fingerprint + stored 201 response |
| `dealership_opening_hours` | Weekly local windows (FR-024) |

### 6.2 Migrations

| Version | Purpose |
|---------|---------|
| **V1** | Baseline schema, indexes, idempotency table |
| **V2** | Demo seed (fixed UUIDs — README) |
| **V3** | Opening hours for demo dealership |
| **V4** | `EXCLUDE` constraints on CONFIRMED overlaps |
| **V5** | List and availability query indexes |
| **V6** | Nullable unique `phone_number` / `email` on `customer` (contacts only) |

### 6.3 Indexing and integrity

- Partial indexes on `appointment` **WHERE status = 'CONFIRMED'`** for overlap probes.
- Exclusion constraints complement application locks (§3.2).

---

## 7. Concurrency and failure modes

| Scenario | Behavior |
|----------|----------|
| Two books same slot | One **201**, one **409** `BOOKING_CONFLICT` |
| Lock timeout | **503** or **409** per config — documented in tests (T079) |
| DB down | Readiness fails; no partial appointment |
| Failed book after validation | **No** `appointment` row (constitution I) — asserted in **T029** / **T118** |
| Idempotent retry | Same key + body → same **201** body |

Micrometer counter **`booking.conflicts`**; structured JSON logs; Actuator health/readiness only public.

### 7.1 Why not cache availability?

Keyloop **#2** requires a **real-time** check before confirm. Caching slot lists or “bookable” flags across requests would:

- Serve **stale** positives when another client books the same technician or bay.
- Split rule versions if cache invalidation lags policy changes.

**Design**: Availability endpoints are **advisory** and cheap to recompute from DB for assessment scale; **booking always re-validates under lock** (FR-010a). At high scale, optional **read replicas** or **materialized free windows** are future options only if POST still runs the same overlap logic (see §10).

---

## 8. Shop realism vs Keyloop minimum

| Capability | Keyloop gate? | Evidence |
|------------|---------------|----------|
| Book + availability + TX concurrency | **Yes** | US1–US2, SC-006 |
| Opening hours | No (impress) | FR-024, `ShopHoursIT` |
| Turnover buffer | No (impress) | FR-025, quickstart 11 |
| Cancel / reschedule | No (product P4) | US6–US7; policies §8.1 |
| OAuth scopes (US4) | No | `OAuthScopeIT`; `scheduling:book` on authenticated booking POST |
| Admin resource CRUD (US5) | No | `AdminResourceIT`; stub `/api/v1/admin/...` (no persistence) |
| Gateway rate limiting | No (P3) | **T098** — [gateway-rate-limit.md](./gateway-rate-limit.md); **429** at proxy, not in-app |

### 8.1 Cancel and reschedule (P4 — not Keyloop gate)

Reviewer-facing summary; runtime in **US6–US7** (T062–T068, T090–T094).

- Overlap ignores **CANCELLED** rows; only **CONFIRMED** blocks technician and bay (FR-018).
- Caller may cancel only appointments they **own** (FR-018a; same resolver rules as FR-006a).
- Optional **Idempotency-Key** on cancel → **200** body replay when key and payload match (FR-018b).
- After cancel, the former interval is bookable again (SC-007).

---

## 9. Testing strategy

Three layers: **Gradle ITs** (Keyloop gate), **E2E journeys** (running API), **k6 perf** (concurrency at scale). Submission HTML: [submission/system-design.html](./submission/system-design.html) §9.

### 9.1 Backend — unit and integration (Gradle)

- **Unit**: overlap, eligibility, shop hours, turnover without Spring.
- **Integration**: Testcontainers Postgres, REST Assured, `ConcurrentBookingIT`, `BookingIdempotencyConcurrentIT`, availability ITs, Problem Details matrix.
- **CI**: `./gradlew test` + OpenAPI contract check (T084).

### 9.2 Business E2E — Playwright (`e2e/`)

Black-box HTTP journeys **J1–J15** vs `localhost:8080` (optional UI **U1–U4**). Catalog: [e2e-user-flows.md](./e2e-user-flows.md). Run: [e2e-run.md](./e2e-run.md).

```bash
docker compose up -d && ./gradlew bootRun
cd e2e && npm ci && npm run test:api
```

Traceability: [e2e-core-requirements-traceability.md](./e2e-core-requirements-traceability.md).

### 9.3 Performance — k6 (`perf/`)

Correctness under load (FR-009, SC-006), not latency vanity. Plan: [api-performance-test-plan.md](./api-performance-test-plan.md). Run: [perf-run.md](./perf-run.md).

| Scenario | Pass signal |
|----------|-------------|
| **P2** hot-slot | **1×201**, **(N−1)×409**; `overlap-audit-exit.sql` → 0 rows |
| **P4** idempotency | Single appointment id for parallel same `Idempotency-Key` |
| **stress-max** | Mixed traffic; overlap audit clean |

Latest dashboard: [submission/perf-report.html](./submission/perf-report.html) · [perf/reports/index.html](../perf/reports/index.html). Snippet: [performance-results-snippet.md](./performance-results-snippet.md) (run `20261202-073027`). CI: `.github/workflows/perf.yml` (optional, non-blocking).

---

## 10. Build for the future (NFR)

| NFR | Approach |
|-----|----------|
| **Reliability** | Single TX booking; idempotency; no `open-in-view` |
| **Scalability** | Stateless API; DB is bottleneck; read replicas noted as future |
| **Observability** | See §10.2 |
| **Maintainability** | `SchedulingPolicy` single rule module; contract-first OpenAPI |
| **Security** | Guest book; JWT lifecycle ownership; [gateway rate limits](./gateway-rate-limit.md) (**T098**); [production-hardening.md](./production-hardening.md) |

### 10.1 Technology stack and justifications

| Technology | Role | Why this choice |
|------------|------|-----------------|
| **Java 21** | Runtime | Virtual threads option; LTS; team familiarity for enterprise APIs. |
| **Spring Boot 3.5** | Framework | Mature REST, validation, security, actuator; fast assessment delivery. |
| **Spring Data JPA** | ORM | Maps rich domain to relational model; pessimistic lock support. |
| **PostgreSQL 16** | Database | ACID + `EXCLUDE`/`tstzrange`; realistic dealership OLTP store. |
| **Flyway** | Migrations | Versioned schema in Git; reproducible CI and reviewer bootstrap. |
| **Testcontainers** | Tests | Real Postgres in `./gradlew test` without manual setup (SC-004). |
| **REST Assured + JUnit 5** | API ITs | Executable contract against running app slice. |
| **OpenAPI 3 + springdoc** | Contract | Part 2 client substitute; CI drift check. |
| **Micrometer + Actuator** | Observability | Standard Spring metrics/health; minimal custom code. |
| **Keycloak** (profile) | OIDC | JWT demos; not on CI gate path |
| **Docker Compose** | Local infra | Postgres (+ optional Keycloak) matching JDBC defaults. |
| **Gradle Kotlin DSL** | Build | Single `backend/` module; wrapper at repo root for reviewers. |

### 10.2 Observability strategy

**Goals**: detect **booking contention**, prove **readiness**, support demo/debug without exposing admin surfaces.

| Signal | Mechanism | Consumer |
|--------|-----------|----------|
| **Liveness / readiness** | Spring Actuator `health` (public); DB-backed readiness | Orchestrator (K8s), reviewer `curl` |
| **Booking contention** | Micrometer counter `booking.conflicts` on **409** conflict path | Dashboards, k6 / perf scripts |
| **Request diagnostics** | Structured JSON logging (`SPRING_PROFILES_ACTIVE=json`) | Central log stack (ELK, CloudWatch) |
| **Security boundary** | `info`, `prometheus` **not** public — `ActuatorPublicOnlyIT` | Prevents metric/info leakage in assessment |
| **Correlation** | MDC request id in web layer (when enabled) | Tie overlap conflicts to traces in production |
| **Future tracing** | OpenTelemetry agent (not wired in assessment) | Latency under lock contention |

**Operations playbook (summary)**:

1. Alert on sustained rise in `booking.conflicts` / book POST ratio (hot slot or capacity issue).
2. Use gateway access logs for **429** vs app **409** ([gateway-rate-limit.md](./gateway-rate-limit.md)).
3. On failed readiness — check Postgres and pool exhaustion (Hikari `maximum-pool-size` documented in `application.yml`).

Load-test narrative and overlap SQL audit: [perf-run.md](./perf-run.md).

**Gateway rate limiting (T098):** Limits live at the **API gateway / reverse proxy**, not in Spring Boot. Clients that exceed per-route budgets receive **429** with `Retry-After`; distinguish from **409** `BOOKING_CONFLICT` via gateway access logs vs `booking.conflicts` metric (see [gateway-rate-limit.md](./gateway-rate-limit.md)).

### 10.3 Deferred hardening (documented, not Keyloop gate)

| Option | When | Notes |
|--------|------|--------|
| **PostgreSQL `EXCLUDE` on `tstzrange`** | Shipped (V4) | Partial indexes on CONFIRMED; complements pessimistic locks |
| **Bipartite matching** for auto-assign | Many techs/bays | Current ascending-UUID tie-break suffices for seed |
| **Read model / slot cache** | High QPS availability | Must not replace FR-010a lock path on POST |
| **Virtual threads** | Lock-heavy load | Java 21; optional Tomcat/Spring config |
| **Transactional outbox** | DMS / notifications | `AppointmentConfirmed` event after commit |
| **Separate scheduling service** | Multi-team scale | Same bounded context extracted later |

---

## 11. GenAI assistance in the design phase

Part 1 asks how GenAI supported **architecture and design**, not only coding. Implementation-time collaboration is in root **README.md** § AI Collaboration Narrative.

| Design activity | GenAI role | Human verification |
|-----------------|------------|-------------------|
| **Scenario → requirements** | Drafted user stories and FR wording from Keyloop Scenario A brief | `/speckit-clarify` and spec **grill** sessions; decisions recorded in `spec.md` (half-open intervals, idempotency replay rules) |
| **Stack selection** | Proposed Spring + Postgres + Testcontainers matrix | Checked against `.specify/memory/constitution.md` and team constraints |
| **Data model** | Suggested entity list and UUID PK pattern | Normalized in `data-model.md`; Flyway as single schema authority |
| **API surface** | First pass OpenAPI paths and Problem Detail shapes | Reviewed for RFC 7807 stability and idempotency header semantics |
| **Concurrency options** | Compared optimistic locking, DB exclusion, serializable isolation | Chose **pessimistic lock ordering + overlap query**; documented trade-offs in §3.2 and `research.md` |
| **Diagrams** | Archify / Mermaid drafts for system and login flows | Corrected for monorepo layout in `docs/architecture/` |
| **NFR / observability** | Listed actuator metrics patterns | Reduced to **P-1** scope: health + `booking.conflicts` + JSON logs |

**Process**: Treat GenAI output as **proposals**. Anything that affects invariants (FR-010a single policy, FR-009 concurrency) required an explicit spec or plan update **before** merge. No architectural decision lived only in chat.

---

## 12. References

- Spec: [spec.md](../specs/001-unified-service-scheduler/spec.md)
- Flows: [user-flows-and-edge-cases.md](../specs/001-unified-service-scheduler/user-flows-and-edge-cases.md)
- Submission index: [submission/index.html](./submission/index.html)
- Interview positioning: [keyloop-submission-positioning.md](./keyloop-submission-positioning.md)
- Gateway rate limits (P3): [gateway-rate-limit.md](./gateway-rate-limit.md) (**T098**)
- Production hardening: [production-hardening.md](./production-hardening.md)