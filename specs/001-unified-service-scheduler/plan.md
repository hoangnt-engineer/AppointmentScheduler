# Implementation Plan: Unified Service Scheduler (Keyloop Scenario A)

**Branch**: `001-unified-service-scheduler` | **Date**: 2026-11-28 | **Spec**: [spec.md](./spec.md)

## Summary

Backend REST scheduler: resource-constrained booking with real-time availability, persistent appointments linking customer, vehicle, technician, and service bay. Concurrency via **transactional pessimistic locks** and **appointment overlap queries** (no PostgreSQL exclusion constraint requirement). Anonymous API with **optional JWT**; RFC 7807 errors. Reference stack: Java 21, Spring Boot 3.5.x, PostgreSQL, Docker Compose, Keycloak for JWT demos.

## Technical Context

| Item | Choice |
|------|--------|
| **Language** | Java 21 LTS |
| **Framework** | Spring Boot 3.5.x, Spring MVC, Spring Data JPA |
| **Security** | Spring Security OAuth2 Resource Server (optional Bearer); invalid JWT → 401 |
| **API** | REST `/api/v1`, springdoc OpenAPI 3, RFC 7807 |
| **Storage** | PostgreSQL 16, Flyway migrations |
| **Testing** | JUnit 5, Mockito, Testcontainers PostgreSQL, REST Assured, concurrency IT |
| **Local ops** | Docker Compose (app, Postgres, Keycloak) |
| **Topology** | One deployable API + one DB for assessment (not a permanent constraint) |

## Constitution Check

| Principle | Status | Evidence in this plan |
|-----------|--------|------------------------|
| **I Correctness** | Pass | Full-interval dual resource; failed book leaves no row |
| **II Provable integrity** | Pass* | Overlap + locks + concurrency IT; *see Complexity Tracking |
| **III Tests** | Pass | Unit + integration + concurrent booking test |
| **IV Deliverables** | Pass | SDD, README, AI narrative, core logic tests |
| **Keyloop Scenario A** | Pass | Maps to US1–US3, FR-001–FR-017 |

### Complexity Tracking

| Decision | Why | Simpler alternative rejected |
|----------|-----|------------------------------|
| No `tstzrange` exclusion constraints (FR-009a) | Grill + spec: pessimistic TX sufficient for assessment scope | Exclusion constraints — stronger but spec explicitly not required |
| Optional JWT in baseline | Demo + FR-006a without blocking anonymous reviewers | Auth-required only — hurts README cURL path |
| Clean Architecture (partial) | Use cases own rules; proportional to assessment size | Full ports/adapters everywhere — YAGNI for first slice |

## Booking transaction (closes concurrency gap)

Single `@Transactional` boundary on confirm booking:

1. Validate request (vehicle/dealership/service type, optional ids together-or-neither).
2. Resolve customer (FR-006a).
3. Compute `[start, end)` from service type duration.
4. Resolve technician–bay pair (explicit or auto-assign with **ascending UUID** sort — spec “lowest id” semantics).
5. Verify eligibility (skills, bay supports type, dealership).
6. **Lock rows**: `SELECT … FOR UPDATE` technician then bay, **ascending id**, `lock_timeout` set (e.g. 5s).
7. **Overlap check**: count/query appointments for that technician OR bay with overlapping `[start, end)` (half-open); if any → 409 `BOOKING_CONFLICT`.
8. Insert appointment; commit.
9. **Idempotency** (when `Idempotency-Key` header present, **FR-010c**): **after successful commit only**, persist key → `appointment_id` + **SHA-256 fingerprint** (see [data-model.md](./data-model.md)); within retention window, duplicate key + same fingerprint → **replay stored 201** (no second insert); same key + different fingerprint → **400** `IDEMPOTENCY_KEY_REUSED`. Parallel POSTs with the same key: single winner under FR-009 locks; others **replay 201** once the row exists. **409** outcomes do **not** write idempotency rows.

Availability endpoints use the **same eligibility and overlap rules** but **no locks** (advisory); booking always re-runs steps 6–8.

## Layering (architecture.mdc / clean-architecture)

```text
src/main/java/com/appointmentscheduler/scheduling/
  domain/          # ServiceInterval, TechnicianBayPair, IntervalOverlap, EligibilityRules (pure Java)
  application/     # SchedulingPolicy (shared); FindAvailabilityService (query); BookAppointmentService (command)
  adapter/
    in/web/        # REST controllers, DTOs, ProblemDetail mapping
    out/persistence/ # JPA repositories, entities
```

- `open-in-view=false`; no entities in REST responses.
- Overlap logic unit-tested in `domain` without Spring.

## API surface (baseline)

| Operation | Purpose |
|-----------|---------|
| `GET …/availability` (range) | Slot list per **Decisions Resolved** + grill grid below |
| `GET …/availability/check` | Single `startTime` → `bookable` + pair ids |
| `POST …/appointments` | Book with re-validate + transaction; optional **`Idempotency-Key`** (grill Q7) |
| `GET …/appointments/{id}` | Read appointment (**P4**, FR-020; ownership) |
| `POST …/appointments/{id}/cancel` | Cancel **CONFIRMED** → **CANCELLED** (**P4**, US6) |
| `POST …/appointments/{id}/reschedule` | New interval + same locking as book (**P4**, US7) |
| `GET …/dealerships/{id}` | Dealership profile (**P3**, FR-021) |
| `GET …/dealerships/{id}/service-types` | Catalog for booking (**P3**, FR-022) |
| `GET …/appointments` | Caller-scoped list (**P3**, FR-023) |

**Policies (P4, pinned in spec)**: second cancel → idempotent **200**; cross-customer cancel → **403**; reschedule on **CANCELLED** → **409**; optional cancel **`Idempotency-Key`** (FR-018b).

## Data model (high level)

- Full schema: [data-model.md](./data-model.md) (**UUID** PKs, partial indexes on `CONFIRMED` overlaps).
- Entities: dealership, customer, vehicle, skill, service_type, junctions, technician, service_bay, appointment.

## Test matrix

| Area | Type |
|------|------|
| `[start, end)` adjacent vs overlap | Unit |
| Skill/bay eligibility | Unit |
| Auto-assign tie-break | Unit |
| Happy book + reject no pair | Integration |
| Concurrent same slot (auto-assign) | Integration `ConcurrentBookingIT` (SC-006) |
| Concurrent shared technician (explicit pairs) | Integration `ConcurrentBookingIT` (SC-006) |
| Optional JWT / invalid 401 | Integration (`mockJwt` in CI; Keycloak in Compose for manual/video) |
| Idempotency-Key replay | Integration — same key → one row; same 201 body |
| Cancel releases slot | Integration **CancelAppointmentIT** (SC-007, P4) |
| Reschedule + conflict | Integration **RescheduleAppointmentIT** (SC-008, P4) |

## Resolved decisions

See spec **Decisions Resolved (plan 2026-11-28)** — slot payload, stepping, transaction order.

## Decisions accepted (2026-11-28)

| ID | Decision |
|----|----------|
| **P-1** | Actuator health/readiness, structured logs, Micrometer `booking.conflicts` |
| **P-2** | JWT `customer_id` claim = customer **UUID** string (fallback `sub` per SDD); realm in SDD |
| **P-3** | Availability range max **31 days** → HTTP 400 if exceeded |
| **P-4** | SDD at **`docs/system-design.md`** |

## Implementation defaults (grill 2026-11-29)

Accepted after grill; **spec.md unchanged** (Keyloop wording only there).

### Milestone & deliverables

- **First implementation slice:** Flyway schema + **frozen seed**, both **availability** GETs, **`POST /appointments`**, shared rules, **`ConcurrentBookingIT`** in one milestone (not book-only first).
- **SDD:** `docs/system-design.md` only; README links, no duplicate SDD body.
- **README:** build/run/test, **Demo UUIDs** table, **AI Collaboration Narrative** section.
- **Video (5–10 min):** Compose up → availability → book → show concurrent **409** (live demo, not slides-only).

### Runtime & packaging

- **Root package:** `com.appointmentscheduler` with `…scheduling.{domain,application,adapter…}`.
- **Default `./gradlew test`:** Testcontainers PostgreSQL; JWT via Spring **`mockJwt()`** + `customer_id`; **no Keycloak in CI**.
- **Compose:** app + Postgres + **Keycloak** for full-stack README and video JWT scenario.

### Time & availability grid

- **API/storage:** UTC only; `dealership.timezone` used for **opening hours** (FR-024).
- **Turnover:** default **15** minutes (`scheduling.turnover-minutes`); set **0** for adjacent-slot demos.
- **Range stepping:** grid from **UTC midnight** on the UTC calendar date of `from`, step = service **`durationMinutes`**; emit slots with **`startTime >= from`** and `< to` (ceil `from` onto grid).
- **Range size:** 31-day max (P-3); **no slot-count cap** in API; docs/video use **short ranges** (≤7 days); SDD notes worst-case JSON size.

### Seed & errors

- **Seed:** single Flyway migration with **fixed demo UUIDs**; README table + shared test constants (e.g. `DemoIds`).
- **409 `BOOKING_CONFLICT`:** generic Problem Detail (stable `code`; no conflicting appointment id).

### Security & ops

- **Actuator:** only **`/actuator/health`** and **readiness** unauthenticated; lock down other actuator endpoints in default config.

### Identifiers & idempotency (grill 2026-11-29 final)

- **Q1:** **UUID** PKs everywhere (API + DB); auto-assign tie-break = **`ORDER BY id ASC`**; spec “lowest technicianId” explained in **SDD** (pattern: [myKaarma](https://docs.mykaarma.com/our-products/scheduler/API/appointment-data-model), [Omni Octo booking](https://docs.omniocto.com/platform-api/scheduling/)).
- **Q7:** **`POST /appointments`** supports optional **`Idempotency-Key`** header (recommended for clients); **24h** retention; align conflict story with Omni `409 slot_taken` + idempotent retry.
- **Q2–Q5:** Checklist gate **api-booking** + **persistence** before tasks; hybrid **tasks.md**; SDD performance honesty; **commit docs** before `tasks.md`.

## Project Structure

### Documentation (this feature)

```text
specs/001-unified-service-scheduler/
├── plan.md              # This file
├── research.md          # Phase 0
├── data-model.md        # Phase 1
├── quickstart.md        # Phase 1 validation scenarios
├── contracts/
│   └── openapi.yaml     # Phase 1 API contract
├── spec.md
├── checklists/          # Requirements-quality gates (see plan § Checklists)
└── tasks.md             # Implementation tasks (generated)
```

### Source (implementation target)

```text
src/main/java/com/appointmentscheduler/scheduling/
  domain/
  application/
  adapter/in/web/
  adapter/out/persistence/
src/test/java/com/appointmentscheduler/...
docker-compose.yml
docs/system-design.md           # Keyloop Part 1 (P-4) — pre-authored outline
docs/keyloop-submission-positioning.md
docs/production-hardening.md
docs/gateway-rate-limit.md
```

## Constitution Check (post-design)

| Gate | Result |
|------|--------|
| Scenario A coverage in contracts | Pass — book + dual availability |
| Concurrency approach documented | Pass — research.md + booking transaction |
| Deliverables traceable | Pass — quickstart → README; openapi → implementation |
| No unjustified constitution violation | Pass — Complexity Tracking documents no exclusion |

## Feature scope (all user stories)

| Story | Priority | Keyloop gate? | Repo implementation (tasks) | Spec / contract |
|-------|----------|---------------|-----------------------------|-----------------|
| **US1** Request & confirm booking | P1 | **Yes** | **T041** — book, concurrency, idempotency (**FR-010c**) | spec US1, FR-001–009, **FR-010c**, openapi `POST /appointments` |
| **US2** Real-time availability | P1 | **Yes** | **T049** — range + check (FR-010; **not** FR-024/025 at gate) | spec US2, openapi availability GETs |
| **US3** Backend deliverable & verification | P1 | **Yes** | **T056** after **T115** | spec US3, FR-012–017, quickstart.md |
| Shop opening hours | P2 | **No** | Phase 13 **T099–T103** | FR-024, data-model `dealership_opening_hours` |
| Turnover buffer | P2 | **No** | Phase 13 **T102**; CI turnover **0** at gate | FR-025, `scheduling.turnover-minutes` |
| **US6** Cancel appointment | P4 | **No** | Phases 7–8, optional | spec US6, FR-018, openapi cancel |
| **US7** Reschedule appointment | P4 | **No** | Phases 7–8, optional | spec US7, FR-019, openapi reschedule |
| Discovery GETs | P3 | **No** | Phase 10 **T087–T111** after gate | FR-021–023 SHOULD |
| **US4** Extended OAuth hardening | P4 | **No** | Phase 12 **T095/T109** | spec Nice to Have |
| **US5** Resource management CRUD | P5 | **No** | Phase 12 **T096/T110** | spec Nice to Have |
| Gateway rate limiting | P3 | **No** | **T098** doc only | [gateway-rate-limit.md](../../docs/gateway-rate-limit.md) |

**Keyloop submission gate:** US1–US3 through **T056** (excludes FR-024/025, US6/7, discovery). **US6/US7 (P4)** and discovery are in repo scope but not required for Scenario A minimum — see spec **Out of Scope** note.

**Still out of scope:** waitlists, payments, DMS, mandated topology, UI — see spec **Out of Scope**.

**Submission (constitution + spec):** [docs/system-design.md](../../docs/system-design.md) (P-4), README + AI narrative, core tests, 5–10 min video (content not repo-tested).

## Requirements traceability (baseline)

| Area | FR / SC | Design artifacts | Verification |
|------|---------|------------------|--------------|
| Booking & assign | FR-001–006, SC-001 | spec, openapi, data-model | Unit + integration |
| Overlap & interval | FR-007–008 | spec clarifications, domain tests | Unit |
| Concurrency | FR-009–009b, SC-002, SC-006 | plan booking TX, data-model | `ConcurrentBookingIT` |
| Availability | FR-010, FR-010a–b, SC-003 | openapi, plan grid, quickstart | Integration |
| Booking idempotency | FR-010c | research.md, data-model `booking_idempotency` | `BookingIdempotencyIT`, `BookingIdempotencyConcurrentIT` |
| Errors | FR-011, SC-005 | research, openapi Problem | Integration |
| Optional JWT | FR-011a, FR-006a | plan grill, P-2 | mockJwt IT; Compose manual |
| Persistence | FR-013 | data-model, Flyway | Migration + IT |
| Deliverables | FR-014–017, SC-004 | README, SDD, quickstart | Manual reviewer |
| Cancel | FR-018–018b, SC-007 (P4) | openapi cancel, data-model | `CancelAppointmentIT`, `CancelPolicyIT`, `ConcurrentCancelBookIT` |
| Reschedule | FR-019–019a, SC-008 (P4) | openapi reschedule | `RescheduleAppointmentIT`, `ConcurrentRescheduleIT` |
| Read appointment | FR-020 (P4) | openapi GET | Integration with ownership |
| Problem codes | SC-005 | openapi Problem | `ProblemDetailsIT` (T076) |
| Discovery | FR-021–023 (P3) | openapi | `DealershipServiceTypesIT`, `AppointmentListIT` |
| Shop hours / turnover | FR-024–025 (P2) | data-model, SDD §4 | `OpeningHoursIT`, `TurnoverBufferIT` |
| CI / Compose | T082–T084 | plan | GitHub Actions + OpenAPI contract step |
| Production posture | — | production-hardening.md | README link in T050 |

## Implementation phases

| Phase | Goal | Exit criteria |
|-------|------|----------------|
| **0** Design | Spec + plan + contracts locked | requirements.md + api-booking checklist reviewed |
| **1** Foundation | Gradle, Spring Boot, Flyway `V1`/`V2`, health | App boots; seed queryable |
| **2** Core scheduling | Domain rules, book + availability, Problem Details | quickstart scenarios 1–3 pass manually or via IT |
| **3** Integrity | Pessimistic locks, overlap, `ConcurrentBookingIT`, metrics | SC-006 satisfied; `booking.conflicts` counter |
| **4** Submission | `docs/system-design.md`, README, OpenAPI publish, AI narrative, video script | SC-004; deliverables checklist green |
| **5** P4 lifecycle | US6 cancel, US7 reschedule, GET appointment | tasks.md Phases 7–8; quickstart 8–9 |
| **6** Optional polish | Keycloak PKCE demo, US4/US5 | Not gating Keyloop baseline |

Phase **5** (P4) after Phase 4 Keyloop-ready; Phase **6** maps to US4/US5 only if time remains.

## Requirements-quality checklists

Reviewer-owned; `[x]` = requirements writing quality, not implementation done.

| Checklist | Path | Focus |
|-----------|------|--------|
| Spec quality (built-in) | [checklists/requirements.md](./checklists/requirements.md) | Specify / clarify gate |
| API & booking | [checklists/api-booking.md](./checklists/api-booking.md) | FR-001–011, contracts, concurrency narrative |
| Persistence | [checklists/persistence.md](./checklists/persistence.md) | data-model vs spec, integrity, UUID |
| Security & auth | [checklists/security-auth.md](./checklists/security-auth.md) | FR-006a, FR-011a, optional JWT baseline |
| Deliverables | [checklists/deliverables.md](./checklists/deliverables.md) | US3, constitution, SDD, README, video |
| Index | [checklists/README.md](./checklists/README.md) | When to run which checklist |

Run **all** checklist files before `/speckit-tasks` or Phase 1 implementation when treating design as release-ready.

## Next steps

1. Review **all** checklists under `checklists/`; resolve CHK items still `[ ]`.
2. **`/speckit-tasks`** — generate dependency-ordered [tasks.md](./tasks.md) from this plan + spec.
3. Execute phases 1–4; author **[docs/system-design.md](../../docs/system-design.md)** in parallel with phase 2–4.