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
4. Resolve technician–bay pair (explicit or auto-assign with lowest ids).
5. Verify eligibility (skills, bay supports type, dealership).
6. **Lock rows**: `SELECT … FOR UPDATE` technician then bay, **ascending id**, `lock_timeout` set (e.g. 5s).
7. **Overlap check**: count/query appointments for that technician OR bay with overlapping `[start, end)` (half-open); if any → 409 `BOOKING_CONFLICT`.
8. Insert appointment; commit.

Availability endpoints use the **same eligibility and overlap rules** but **no locks** (advisory); booking always re-runs steps 6–8.

## Layering (architecture.mdc / clean-architecture)

```text
src/main/java/.../scheduling/
  domain/          # interval overlap, eligibility rules (pure Java)
  application/     # BookAppointment, FindAvailability use cases
  adapter/
    in/web/        # REST controllers, DTOs, ProblemDetail mapping
    out/persistence/ # JPA repositories, entities
```

- `open-in-view=false`; no entities in REST responses.
- Overlap logic unit-tested in `domain` without Spring.

## API surface (baseline)

| Operation | Purpose |
|-----------|---------|
| `GET/POST …/availability` (range) | Slot list per **Decisions Resolved** |
| `GET/POST …/availability/check` | Single `startTime` → `bookable` + pair ids |
| `POST …/appointments` | Book with re-validate + transaction above |

## Data model (high level)

- `dealership`, `customer`, `vehicle`, `skill`, `service_type`, `service_type_skill`, `technician`, `technician_skill`, `service_bay`, `bay_service_type`, `appointment` (`start`, `end`, FKs, status `CONFIRMED`).
- Indexes: `(technician_id, start, end)`, `(service_bay_id, start, end)` for overlap queries.

## Test matrix

| Area | Type |
|------|------|
| `[start, end)` adjacent vs overlap | Unit |
| Skill/bay eligibility | Unit |
| Auto-assign tie-break | Unit |
| Happy book + reject no pair | Integration |
| Concurrent same slot | Integration (SC-006) |
| Optional JWT / invalid 401 | Integration |

## Resolved decisions

See spec **Decisions Resolved (plan 2026-11-28)** — slot payload, stepping, transaction order.

## Decisions accepted (2026-11-28)

| ID | Decision |
|----|----------|
| **P-1** | Actuator health/readiness, structured logs, Micrometer `booking.conflicts` |
| **P-2** | JWT `customer_id` claim (fallback `sub` per SDD); realm documented in SDD |
| **P-3** | Availability range max **31 days** → HTTP 400 if exceeded |
| **P-4** | SDD at **`docs/system-design.md`** |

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
└── tasks.md             # Phase 2 (/speckit-tasks)
```

### Source (implementation target)

```text
src/main/java/.../scheduling/
  domain/
  application/
  adapter/in/web/
  adapter/out/persistence/
src/test/java/...
docker-compose.yml
docs/system-design.md    # Keyloop Part 1 (P-4)
```

## Constitution Check (post-design)

| Gate | Result |
|------|--------|
| Scenario A coverage in contracts | Pass — book + dual availability |
| Concurrency approach documented | Pass — research.md + booking transaction |
| Deliverables traceable | Pass — quickstart → README; openapi → implementation |
| No unjustified constitution violation | Pass — Complexity Tracking documents no exclusion |

## Next steps

1. **`/speckit-tasks`** — generate `tasks.md`.
2. Implement: Flyway schema per `data-model.md`, OpenAPI-aligned controllers, concurrency IT.
3. Author **`docs/system-design.md`** from plan + research (Keyloop Part 1).