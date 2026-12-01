# E2E test catalog — business & user journeys

**Purpose**: End-to-end tests named by **what the user does**, not by Java class or package.  
**Sources**: [user-flows-and-edge-cases.md](../specs/001-unified-service-scheduler/user-flows-and-edge-cases.md), [quickstart.md](../specs/001-unified-service-scheduler/quickstart.md), [quickstart demo UUIDs](../README.md#demo-uuids-frozen-seed).

**Out of scope for v1 E2E**: Manager admin CRUD (US5 stubs), gateway rate limits, shop-floor tablet UI.

---

## Test pyramid vs this repo

| Layer | Already exists | E2E adds |
|-------|----------------|----------|
| Unit / policy | `*Test.java` | — |
| API integration | `*IT.java` + Testcontainers + MockMvc | — |
| **E2E** | Manual quickstart only | **Real HTTP** (and optionally **browser**) over a running stack |

E2E must **not** duplicate every `*IT`; cover **journeys** that cross UI + auth + API or full black-box API with compose.

---

## Environment (target)

| Service | URL | Profile |
|---------|-----|---------|
| API | `http://localhost:8080` | `keycloak` when testing login |
| Keycloak | `http://localhost:8081` | `docker compose --profile keycloak` or `authorization-server/` |
| Postgres | `localhost:5433` | `docker compose up` |
| Demo UI | `http://localhost:5173` | `frontend/` (Playwright) |

**CI option A**: Playwright + Testcontainers or compose action, health gates, then journeys.  
**CI option B**: API-only E2E (REST Assured / fetch) against `@SpringBootTest(webEnvironment=RANDOM_PORT)` — faster, no browser; still **flow-named**.

Recommendation: **Journey 1–6 API black-box** first; **Journey U1–U3** Playwright when UI stabilizes.

---

## Personas & demo data

| Persona | Identity | Vehicle | Notes |
|---------|----------|---------|--------|
| **Alex** (customer) | `customer_id` = `550e8400-e29b-41d4-a716-446655440021` | `550e8400-e29b-41d4-a716-446655440031` | Keycloak user `demo-alex` / `demo` |
| **Blair** (customer) | `550e8400-e29b-41d4-a716-446655440022` | `550e8400-e29b-41d4-a716-446655440032` | Second customer for cross-owner tests |
| **Guest** | No Bearer | Any demo vehicle | FR-011a anonymous book |
| **Integrator** | No UI | Uses API only | F0 → F1 → F2 |

Dealership: `550e8400-e29b-41d4-a716-446655440010`. Oil change type: `550e8400-e29b-41d4-a716-446655440041` (60m).

Use **future UTC** slot times (e.g. year 2035) to avoid seed collisions across runs.

---

## Core requirements (Scenario A)

Black-box matrix keyed to Keyloop requirements 1–3: **[e2e-core-requirements-traceability.md](./e2e-core-requirements-traceability.md)**. Specs: `e2e/api/cr1-*.spec.ts`, `cr2-*.spec.ts`, `cr3-*.spec.ts`, `cr-conflicts-lifecycle.spec.ts`.

---

## Tier 1 — Keyloop gate journeys (must pass)

### J1 — Guest books after checking availability (F0 → F1 → F2-A)

**Story**: Driver finds an oil-change slot and books without logging in.

| Step | User / system action | Success criteria |
|------|----------------------|----------------|
| 1 | (Optional) GET dealership + service types | 200; oil type present |
| 2 | GET availability 7-day range | `slots[]` non-empty for oil type |
| 3 | GET availability check for one slot | `bookable: true` |
| 4 | POST book (vehicle, type, dealership, `startTime`, no tech/bay) | **201**; body has customer, vehicle, technician, serviceBay |
| 5 | GET availability check same slot | `bookable: false` |

**Flow refs**: Quickstart 1, US1, F1, F2-A.

---

### J2 — Integrator sees validation, not silent failure (F2 unhappy paths)

**Story**: Bad booking attempts get clear errors.

| Step | Action | Expected |
|------|--------|----------|
| 1 | POST book with only `technicianId` (no bay) | **400** validation |
| 2 | POST book at slot already confirmed in J1 (or parallel setup) | **409** `BOOKING_CONFLICT` |

**Flow refs**: Quickstart 2, F2-1–3.

---

### J3 — Second customer loses race for same slot (F1 → F2 stale book)

**Story**: Availability said yes; someone else books first; second POST must fail.

| Step | Action | Expected |
|------|--------|----------|
| 1 | Slot S is bookable via check | `bookable: true` |
| 2 | Client A books S | **201** |
| 3 | Client B POST same `startTime` (different vehicle OK) | **409**; at most one appointment row for S |

**Flow refs**: Quickstart 3, F2-15, SC-006.

---

### J4 — Optional JWT does not block guest; bad token fails (FR-011a)

**Story**: Same API with and without login.

| Step | Action | Expected |
|------|--------|----------|
| 1 | POST book, no `Authorization` | **201** |
| 2 | POST book, `Bearer` garbage | **401** |
| 3 | POST book, valid JWT `customer_id` = vehicle owner | **201** |
| 4 | POST book, JWT owner ≠ vehicle owner | **403** or **400** per spec path |

**Flow refs**: Quickstart 5, F2-10–11.

---

### J5 — Safe retry with Idempotency-Key (F2-20–21)

**Story**: Mobile app retries after timeout; must not double-book.

| Step | Action | Expected |
|------|--------|----------|
| 1 | POST with `Idempotency-Key: e2e-j5-{runId}` | **201**; note `id` |
| 2 | Repeat same body + key | **201**; same `id` |
| 3 | Same key, different `startTime` | **400** `IDEMPOTENCY_KEY_REUSED` |

**Flow refs**: Quickstart 7.

---

### J6 — Range query guardrail (F1-5)

| Step | Action | Expected |
|------|--------|----------|
| 1 | GET availability with `from`/`to` > 31 days | **400** `RANGE_TOO_WIDE` |

**Flow refs**: Quickstart 6.

---

## Tier 2 — Product journeys (P3/P4)

### J7 — Cancel frees capacity (F4)

| Step | Action | Expected |
|------|--------|----------|
| 1 | Book appointment at T | **201** |
| 2 | POST cancel | **200** `CANCELLED` |
| 3 | Check or book at T | Slot bookable again |

**Flow refs**: Quickstart 8, US6.

---

### J8 — Reschedule moves job (F5)

| Step | Action | Expected |
|------|--------|----------|
| 1 | Book at T1 | **201** |
| 2 | Reschedule to free T2 | **200**; times updated |
| 3 | Reschedule to T1 while T1 held by another booking | **409**; still at T2 |

**Flow refs**: Quickstart 9, US7.

---

### J9 — Customer sees own appointments (F3)

| Step | Action | Expected |
|------|--------|----------|
| 1 | Book as Alex's vehicle | **201** |
| 2 | GET list with Alex `customerId` or Alex JWT | Includes new appointment |
| 3 | Blair JWT list | Does not include Alex's appointment |

**Flow refs**: FR-023, discovery.

---

## Tier 3 — UI journeys (Playwright, `frontend/`)

### U1 — Guest books from demo UI

| Step | User action | Verify |
|------|-------------|--------|
| 1 | Open home, stay guest | Book tab visible |
| 2 | Load slots, pick time, Book | Success JSON / toast; appointment id shown |
| 3 | Refresh “My appointments” with customer filter | Row appears |

---

### U2 — Sign in with Keycloak, book as Alex

| Step | User action | Verify |
|------|-------------|--------|
| 1 | Sign in (PKCE) as `demo-alex` | Auth status signed in |
| 2 | Book Alex's vehicle slot | **201** via network tab or UI |
| 3 | List appointments while signed in | Scoped to Alex |

**Requires**: Keycloak + `SPRING_PROFILES_ACTIVE=keycloak`.

---

### U3 — Sign in and cancel from UI

| Step | User action | Verify |
|------|-------------|--------|
| 1 | Book as Alex (U2) | Confirmed row |
| 2 | Cancel from list | Status CANCELLED |

---

## Tier 2b — Discovery & read paths (from [user-flows-and-edge-cases.md](../specs/001-unified-service-scheduler/user-flows-and-edge-cases.md))

### J11 — Discover dealership and catalog (F0)

| Step | Action | Expected |
|------|--------|----------|
| 1 | GET dealership | **200** `name`, `timeZone` |
| 2 | GET service-types | **200**; oil type `durationMinutes` = 60 |
| 3 | GET availability with returned `serviceTypeId` | **200**; `slots[]` non-empty |
| (edge) | GET unknown dealership id | **404** `NOT_FOUND` |

**Flow refs**: F0, quickstart scenario 10.

### J12 — GET appointment by id (F3)

| Step | Action | Expected |
|------|--------|----------|
| 1 | POST book | **201** |
| 2 | GET `/appointments/{id}` | **200** `CONFIRMED`, same `startTime` |
| (edge) | GET unknown id | **404** `NOT_FOUND` |

**Flow refs**: F3-1, F3-2.

### J13 — Cancel idempotent (F4-3)

| Step | Action | Expected |
|------|--------|----------|
| 1 | Book then cancel | **200** `CANCELLED` |
| 2 | POST cancel again | **200** still `CANCELLED` |

**Flow refs**: F4-3, US6.

### J14 — List with status filter (F3-4)

| Step | Action | Expected |
|------|--------|----------|
| 1 | Book → cancel | — |
| 2 | GET list `status=CANCELLED` | Includes row |
| 3 | GET list `status=CONFIRMED` | Excludes row |

**Flow refs**: F3-4, AppointmentListIT parity.

### J15 — Explicit pair book (F2-B)

| Step | Action | Expected |
|------|--------|----------|
| 1 | POST with `technicianId` + `serviceBayId` | **201**; body matches pair |

**Flow refs**: F2-B, FR-001.

---

## Tier 4 — Senior slice (optional CI job)

### J16 — Shop hours & turnover

Run only when `scheduling.enforce-opening-hours=true` and `turnover-minutes=15` (see quickstart §11). Not default Keyloop baseline.

---

## Implementation conventions (for `e2e/`)

1. **File names**: `j1-guest-book-after-availability.spec.ts`, not `BookingHappyPathIT`.
2. **One journey per file**; steps map to table above (comments or BDD `test.step`).
3. **Independent runs**: unique slot times or `runId` suffix; no shared DB mutation across parallel workers without isolation.
4. **Assertions**: user-visible outcomes (HTTP status + problem `code`, UI text), not internal beans.
5. **Do not replace** existing `*IT` in `backend/` — E2E is additive under `e2e/`.

---

## Traceability

| Journey | Quickstart | User flow | US |
|---------|------------|-----------|-----|
| J1 | 1 | F0,F1,F2-A | US1, US2 |
| J2 | 2 | F2 | US1 |
| J3 | 3 | F1,F2 | US2 |
| J4 | 5 | F2,E | US1 |
| J5 | 7 | F2,H | US1 |
| J6 | 6 | F1 | US2 |
| J7 | 8 | F4 | US6 |
| J8 | 9 | F5 | US7 |
| J9 | 10 | F3 | US3 |
| J11 | 10 | F0 | US3 |
| J12 | — | F3 | US3 |
| J13 | 8 | F4 | US6 |
| J14 | — | F3 | US3 |
| J15 | — | F2-B | US1 |
| U1–U3 | — | F2 + UI | demo |