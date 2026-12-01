# System Design Document — Unified Service Scheduler (Keyloop Scenario A)

**Authoring target**: Keyloop Technical Assessment Part 1 · **Repo**: AppointmentScheduler · **API**: `specs/001-unified-service-scheduler/contracts/openapi.yaml`

**Status**: Design-complete (implementation follows [tasks.md](../specs/001-unified-service-scheduler/tasks.md)). Sections marked *(implement)* tie to Flyway and Spring Boot.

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

---

## 2. Context

```text
[Client: cURL / OpenAPI / IT] --REST--> [Spring Boot API] --JPA--> [PostgreSQL]
                              optional JWT (Keycloak in Compose)
```

**Interactive diagrams** (monorepo + demo UI login): [architecture/index.html](./architecture/index.html) · [architecture.md](./architecture/architecture.md).

- Single deployable **scheduling bounded context** (`com.appointmentscheduler.scheduling`).
- UTC instants in API and DB; dealership **IANA timezone** for open/close rules (FR-024).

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
- **Database**: PostgreSQL **partial exclusion** on technician, bay, and vehicle (`V4__resource_exclusion_constraints.sql`) — production-style defense in depth; maps to **409** at the API.

### 3.3 Booking transaction (summary)

See [plan.md](../specs/001-unified-service-scheduler/plan.md) — validate → resolve customer → compute `[start,end)` → resolve pair → lock resources → overlap query → insert → idempotency record.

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

Default **random** among eligible free pairs (`scheduling.auto-assign-strategy: random`) to spread concurrent load; optional **`lowest`** for deterministic demos (UUID sort — README table). Availability range uses a **seeded** pick per slot start so grid responses stay stable.

### 4.4 Shop hours (FR-024)

Weekly **local** open/close per dealership (`dealership_opening_hours`). A candidate slot is valid only if **entire** `[start, end)` lies within open windows when expressed in `dealership.timezone` (handles DST via `ZonedDateTime`).

### 4.5 Customer resolution (FR-006a)

JWT `customer_id` → optional body `customerId` → vehicle owner. Mismatch → reject. Anonymous booking allowed for assessment; production path in [production-hardening.md](./production-hardening.md).

---

## 5. API and errors

- REST `/api/v1`, OpenAPI 3, Problem Details (`application/problem+json`) with stable `code`.
- Idempotency-Key on book (and optional cancel): 24h retention; **SHA-256** request fingerprint per data-model; **201** replay only after success (not after **409**).
- Availability: range (max 31 days) + single check; stale check → book may still **409**.

---

## 6. Data model

PostgreSQL 16, Flyway, UUID PKs. See [data-model.md](../specs/001-unified-service-scheduler/data-model.md).

**Migrations**: `V1` schema, `V2` demo seed, `V3` opening hours seed *(implement T099)*.

Partial indexes on `appointment` **WHERE status = 'CONFIRMED'`** for overlap probes.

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

- **Unit**: overlap, eligibility, shop hours, turnover without Spring.
- **Integration**: Testcontainers Postgres, REST Assured, `ConcurrentBookingIT`, availability ITs, Problem Details matrix.
- **CI**: `./gradlew test` + OpenAPI contract check (T084).

---

## 10. Build for the future (NFR)

| NFR | Approach |
|-----|----------|
| **Reliability** | Single TX booking; idempotency; no `open-in-view` |
| **Scalability** | Stateless API; DB is bottleneck; read replicas noted as future |
| **Observability** | Metrics, health, correlation id in logs |
| **Maintainability** | `SchedulingPolicy` single rule module; contract-first OpenAPI |
| **Security** | Optional JWT; [gateway rate limits](./gateway-rate-limit.md) (**T098**); [production checklist](./production-hardening.md) |

**Gateway rate limiting (T098):** Limits live at the **API gateway / reverse proxy**, not in Spring Boot. Clients that exceed per-route budgets receive **429** with `Retry-After`; distinguish from **409** `BOOKING_CONFLICT` via gateway access logs vs `booking.conflicts` metric (see [gateway-rate-limit.md](./gateway-rate-limit.md)).

### 10.1 Deferred hardening (documented, not Keyloop gate)

| Option | When | Notes |
|--------|------|--------|
| **PostgreSQL `EXCLUDE` on `tstzrange`** | Shipped (V4) | Partial indexes on CONFIRMED; complements pessimistic locks |
| **Bipartite matching** for auto-assign | Many techs/bays | Current ascending-UUID tie-break suffices for seed |
| **Read model / slot cache** | High QPS availability | Must not replace FR-010a lock path on POST |
| **Virtual threads** | Lock-heavy load | Java 21; optional Tomcat/Spring config |
| **Transactional outbox** | DMS / notifications | `AppointmentConfirmed` event after commit |
| **Separate scheduling service** | Multi-team scale | Same bounded context extracted later |

---

## 11. AI collaboration

Documented in root **README.md** § AI Collaboration Narrative — Spec Kit for requirements, Cursor for implementation, explicit grill/clarify sessions in `spec.md`.

---

## 12. References

- Spec: [spec.md](../specs/001-unified-service-scheduler/spec.md)
- Flows: [user-flows-and-edge-cases.md](../specs/001-unified-service-scheduler/user-flows-and-edge-cases.md)
- Interview positioning: [keyloop-submission-positioning.md](./keyloop-submission-positioning.md)
- Gateway rate limits (P3): [gateway-rate-limit.md](./gateway-rate-limit.md) (**T098**)
- Production hardening: [production-hardening.md](./production-hardening.md)