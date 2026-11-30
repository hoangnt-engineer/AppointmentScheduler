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

---

## 2. Context

```text
[Client: cURL / OpenAPI / IT] --REST--> [Spring Boot API] --JPA--> [PostgreSQL]
                              optional JWT (Keycloak in Compose)
```

- Single deployable **scheduling bounded context** (`com.appointmentscheduler.scheduling`).
- UTC instants in API and DB; dealership **IANA timezone** for open/close rules (FR-024).

---

## 3. Architecture

### 3.1 Layering (Clean Architecture, proportional)

| Layer | Responsibility |
|--------|----------------|
| **domain** | `IntervalOverlap`, `EligibilityRules`, `ShopHours`, `TurnoverPolicy` — pure Java, no Spring |
| **application** | `SchedulingPolicy`, `BookAppointmentService`, `FindAvailabilityService`, `CustomerResolver` — orchestration |
| **adapter.in.web** | REST, RFC 7807, DTOs, security |
| **adapter.out.persistence** | JPA entities, repositories, Flyway |

**Anti-drift rule**: Availability and booking **must** call the same `SchedulingPolicy` (FR-010a).

### 3.2 Key design choice: pessimistic locks + overlap query

- **Not** using PostgreSQL `tstzrange` exclusion constraints (FR-009a) — overlap verified **inside** the transaction after `FOR UPDATE` on technician and bay rows (ascending UUID order).
- **Why**: Spec + grill locked this; integration tests prove SC-006; simpler ops for assessment DB.
- **Trade-off**: Correctness depends on application discipline; exclusion constraints would be phase-2 hardening.

### 3.3 Booking transaction (summary)

See [plan.md](../specs/001-unified-service-scheduler/plan.md) — validate → resolve customer → compute `[start,end)` → resolve pair → lock resources → overlap query → insert → idempotency record.

---

## 4. Domain rules

### 4.1 Intervals

Half-open **`[start, end)`**. Interior overlap forbidden on technician and bay for `CONFIRMED` appointments.

**Turnover buffer** (FR-025): For availability and overlap checks, effective busy window on each resource is **`[start, end + turnover)`** where `turnover` defaults to **15 minutes** (`scheduling.turnover-minutes`). Back-to-back jobs with zero gap are only allowed when turnover is **0** (Keyloop original demo mode).

### 4.2 Eligibility

- Technician: same dealership, holds **all** skills required by service type.
- Bay: same dealership, **supports** service type in reference data.
- Vehicle: belongs to requested dealership.

### 4.3 Auto-assign

Lowest `technicianId`, then lowest `serviceBayId` among eligible free pairs (UUID sort order — documented in README demo table).

### 4.4 Shop hours (FR-024)

Weekly **local** open/close per dealership (`dealership_opening_hours`). A candidate slot is valid only if **entire** `[start, end)` lies within open windows when expressed in `dealership.timezone` (handles DST via `ZonedDateTime`).

### 4.5 Customer resolution (FR-006a)

JWT `customer_id` → optional body `customerId` → vehicle owner. Mismatch → reject. Anonymous booking allowed for assessment; production path in [production-hardening.md](./production-hardening.md).

---

## 5. API and errors

- REST `/api/v1`, OpenAPI 3, Problem Details (`application/problem+json`) with stable `code`.
- Idempotency-Key on book (and optional cancel): 24h retention, fingerprint, replay.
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
| Idempotent retry | Same key + body → same **201** body |

Micrometer counter **`booking.conflicts`**; structured JSON logs; Actuator health/readiness only public.

---

## 8. Shop realism vs Keyloop minimum

| Capability | Keyloop gate? | Evidence |
|------------|---------------|----------|
| Book + availability + TX concurrency | **Yes** | US1–US2, SC-006 |
| Opening hours | No (impress) | FR-024, `ShopHoursIT` |
| Turnover buffer | No (impress) | FR-025, quickstart 11 |
| Cancel / reschedule | No (product P4) | US6–US7 |
| OAuth scopes (US4) | No | Backlog T095 |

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
| **Security** | Optional JWT; gateway rate-limit pattern doc; production checklist |

---

## 11. AI collaboration

Documented in root **README.md** § AI Collaboration Narrative *(implement T051)* — spec Kit for requirements, Cursor for implementation, explicit grill/clarify sessions in `spec.md`.

---

## 12. References

- Spec: [spec.md](../specs/001-unified-service-scheduler/spec.md)
- Flows: [user-flows-and-edge-cases.md](../specs/001-unified-service-scheduler/user-flows-and-edge-cases.md)
- Interview positioning: [keyloop-submission-positioning.md](./keyloop-submission-positioning.md)