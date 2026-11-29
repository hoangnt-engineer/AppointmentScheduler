# Tasks: Unified Service Scheduler (Keyloop Scenario A)

**Input**: [spec.md](./spec.md) · [plan.md](./plan.md) · [data-model.md](./data-model.md) · [contracts/openapi.yaml](./contracts/openapi.yaml) · [research.md](./research.md) · [quickstart.md](./quickstart.md)

**Prerequisites**: Design committed on `main` (grill: checklist gate **api-booking** + **persistence** before implementation).

**Tests**: **Required** — spec FR-014 / SC-002 / SC-006 mandate automated core logic and concurrency coverage.

**Organization**: Hybrid per plan — **Setup → Foundational → US1 → US2 → US3 (deliverables) → Polish** (US4/US5 out of scope).

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Parallelizable (different files, no ordering dependency among incomplete work)
- **[Story]**: US1, US2, or US3 only in story phases

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Gradle + Spring Boot shell, profiles, Compose, test harness (plan Phase 1).

- [ ] T001 Create Gradle wrapper and `settings.gradle.kts` at repository root
- [ ] T002 Create `build.gradle.kts` with Java 21, Spring Boot 3.5.x, JPA, Flyway, PostgreSQL driver, Actuator, Micrometer, springdoc-openapi, Testcontainers, JUnit 5, REST Assured, Spring Security OAuth2 resource server
- [ ] T003 Create `src/main/java/com/appointmentscheduler/AppointmentSchedulerApplication.java`
- [ ] T004 Create `src/main/resources/application.yml` and `application-test.yml` (datasource, `spring.jpa.open-in-view=false`, Flyway enabled, lock timeout placeholder)
- [ ] T005 [P] Create `docker-compose.yml` with PostgreSQL 16; optional Keycloak service profile for manual/video (plan grill)
- [ ] T006 [P] Add `.gitignore` entries for Gradle `build/`, IDE, local env (no `.env` committed)
- [ ] T007 [P] Configure springdoc OpenAPI grouping for `/api/v1` in `src/main/java/com/appointmentscheduler/config/OpenApiConfig.java`
- [ ] T008 [P] Create `src/test/java/com/appointmentscheduler/support/AbstractIntegrationTest.java` with Testcontainers PostgreSQL

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Schema, seed, domain primitives, security skeleton, error model — **blocks all user stories**.

**Checkpoint**: `./gradlew bootRun` starts; Flyway applies; seed UUIDs exist.

- [ ] T009 Create `src/main/resources/db/migration/V1__schema.sql` per [data-model.md](./data-model.md) (all tables, CHECK/UNIQUE/FK, partial indexes on `appointment`)
- [ ] T010 Map `booking_idempotency` in V1 per data-model (`idempotency_key`, `request_fingerprint`, `appointment_id`, `response_body`, `expires_at`)
- [ ] T011 Map `appointment` in V1: `appointment.end_at` > `appointment.start_at`; `appointment.status` CHECK CONFIRMED only (data-model § appointment)
- [ ] T012 Map `service_type.duration_minutes` CHECK >0 and <=1440 (data-model § service_type)
- [ ] T013 Create `src/main/resources/db/migration/V2__demo_seed.sql` with fixed demo UUIDs (data-model § Demo seed targets; README table later in US3)
- [ ] T014 Create `src/test/java/com/appointmentscheduler/support/DemoIds.java` constants matching V2 seed
- [ ] T015 [P] Create JPA entity `DealershipEntity` → `src/main/java/com/appointmentscheduler/scheduling/adapter/out/persistence/entity/DealershipEntity.java` (UUID `dealership.id`)
- [ ] T016 [P] Create `CustomerEntity`, `VehicleEntity` with `vehicle.vin` UNIQUE per dealership scope (data-model § vehicle)
- [ ] T017 [P] Create `SkillEntity`, `ServiceTypeEntity`, junction entities `ServiceTypeSkillEntity`, `TechnicianSkillEntity`, `BayServiceTypeEntity`
- [ ] T018 [P] Create `TechnicianEntity`, `ServiceBayEntity` (lock targets for FR-009)
- [ ] T019 [P] Create `AppointmentEntity` with `appointment.start_at`, `appointment.end_at`, FK set (data-model § appointment)
- [ ] T020 [P] Create `BookingIdempotencyEntity` (data-model § booking_idempotency)
- [ ] T021 Create Spring Data repositories under `.../adapter/out/persistence/` for eligibility and overlap queries
- [ ] T022 Implement pure `IntervalOverlap` in `src/main/java/com/appointmentscheduler/scheduling/domain/IntervalOverlap.java` ([start, end) semantics)
- [ ] T023 [P] Implement `EligibilityRules` in `src/main/java/com/appointmentscheduler/scheduling/domain/EligibilityRules.java` (skills, bay support, dealership)
- [ ] T024 Create `ProblemDetailFactory` + stable codes in `src/main/java/com/appointmentscheduler/scheduling/adapter/in/web/problem/` (FR-011; research.md codes)
- [ ] T025 Configure Spring Security: anonymous + optional JWT, invalid Bearer → 401, `mockJwt` test support in `src/main/java/com/appointmentscheduler/config/SecurityConfig.java`
- [ ] T026 [P] Unit test `IntervalOverlapTest` in `src/test/java/com/appointmentscheduler/scheduling/domain/IntervalOverlapTest.java`
- [ ] T027 [P] Unit test `EligibilityRulesTest` in `src/test/java/com/appointmentscheduler/scheduling/domain/EligibilityRulesTest.java`
- [ ] T028 Integration smoke: `FlywayMigrationIT` applies V1/V2 in `src/test/java/com/appointmentscheduler/scheduling/FlywayMigrationIT.java`

---

## Phase 3: User Story 1 — Request and confirm booking (Priority: P1) MVP

**Goal**: `POST /api/v1/appointments` with auto/explicit assign, customer resolution, transactional locks, idempotency (spec US1, FR-001–009).

**Independent Test**: Seed loaded → valid book → 201 with customer, vehicle, technician, bay (spec US1 scenario 1).

### Tests for User Story 1

- [ ] T029 [P] [US1] `BookingHappyPathIT` in `src/test/java/com/appointmentscheduler/scheduling/booking/BookingHappyPathIT.java`
- [ ] T030 [P] [US1] `BookingValidationIT` (partial ids, skill/bay/dealership rejects) in `src/test/java/com/appointmentscheduler/scheduling/booking/BookingValidationIT.java`
- [ ] T031 [P] [US1] `BookingCustomerResolutionIT` (anonymous, customerId mismatch, mockJwt) in `src/test/java/com/appointmentscheduler/scheduling/booking/BookingCustomerResolutionIT.java`
- [ ] T032 [P] [US1] `ConcurrentBookingIT` — same slot + shared technician cases (spec SC-006) in `src/test/java/com/appointmentscheduler/scheduling/booking/ConcurrentBookingIT.java`
- [ ] T033 [P] [US1] `BookingIdempotencyIT` (quickstart scenario 7) in `src/test/java/com/appointmentscheduler/scheduling/booking/BookingIdempotencyIT.java`
- [ ] T034 [P] [US1] Unit `AutoAssignTieBreakTest` (ORDER BY id ASC) in `src/test/java/com/appointmentscheduler/scheduling/domain/AutoAssignTieBreakTest.java`

### Implementation for User Story 1

- [ ] T035 [US1] Implement `CustomerResolver` for FR-006a in `src/main/java/com/appointmentscheduler/scheduling/application/CustomerResolver.java`
- [ ] T036 [US1] Implement `ResourcePairResolver` (explicit vs auto-assign) in `src/main/java/com/appointmentscheduler/scheduling/application/ResourcePairResolver.java`
- [ ] T037 [US1] Implement `BookAppointmentService` with plan booking transaction steps 1–9 in `src/main/java/com/appointmentscheduler/scheduling/application/BookAppointmentService.java`
- [ ] T038 [US1] Add pessimistic lock + overlap SQL per data-model § Pessimistic locking in repository layer
- [ ] T039 [US1] Implement `IdempotencyService` using `booking_idempotency` (24h TTL, fingerprint, replay 201) in `src/main/java/com/appointmentscheduler/scheduling/application/IdempotencyService.java`
- [ ] T040 [P] [US1] Create request/response DTOs aligned with `contracts/openapi.yaml` in `.../adapter/in/web/dto/`
- [ ] T041 [US1] Implement `AppointmentController` `POST /api/v1/appointments` + `Idempotency-Key` header in `src/main/java/com/appointmentscheduler/scheduling/adapter/in/web/AppointmentController.java`
- [ ] T042 [US1] Wire Micrometer counter `booking.conflicts` on 409 in `BookAppointmentService` (P-1)
- [ ] T043 [US1] Ensure all US1 integration tests pass (`./gradlew test --tests '*booking*'`)

**Checkpoint**: US1 complete — book, concurrency, idempotency, JWT paths per quickstart 1–2, 4, 5, 7.

---

## Phase 4: User Story 2 — Real-time availability (Priority: P1)

**Goal**: Range + single-slot GETs; same rules as booking; P-3 max range (spec US2, FR-010).

**Independent Test**: Free resources → slot listed and `bookable: true`; after book → check false / book 409 (US2 scenarios 1–4).

### Tests for User Story 2

- [ ] T044 [P] [US2] `AvailabilityRangeIT` in `src/test/java/com/appointmentscheduler/scheduling/availability/AvailabilityRangeIT.java`
- [ ] T045 [P] [US2] `AvailabilityCheckIT` in `src/test/java/com/appointmentscheduler/scheduling/availability/AvailabilityCheckIT.java`
- [ ] T046 [P] [US2] `AvailabilityRangeLimitIT` (31-day `RANGE_TOO_WIDE`) in `src/test/java/com/appointmentscheduler/scheduling/availability/AvailabilityRangeLimitIT.java`
- [ ] T047 [P] [US2] `AvailabilityStaleCheckIT` (check true then book consumes slot) in `src/test/java/com/appointmentscheduler/scheduling/availability/AvailabilityStaleCheckIT.java`

### Implementation for User Story 2

- [ ] T048 [US2] Implement UTC grid stepping (plan grill: ceil `from`, UTC midnight anchor) in `src/main/java/com/appointmentscheduler/scheduling/domain/SlotGrid.java`
- [ ] T049 [US2] Implement `FindAvailabilityService` (range + check, pair ids in payload) in `src/main/java/com/appointmentscheduler/scheduling/application/FindAvailabilityService.java`
- [ ] T050 [US2] Implement `AvailabilityController` for paths in `contracts/openapi.yaml` in `src/main/java/com/appointmentscheduler/scheduling/adapter/in/web/AvailabilityController.java`
- [ ] T051 [US2] Document correctness-first availability in `docs/system-design.md` § performance (grill Q4) — stub section if SDD not started
- [ ] T052 [US2] Ensure US2 integration tests pass (`./gradlew test --tests '*availability*'`)

**Checkpoint**: US1 + US2 — quickstart scenarios 1–3, 6 satisfied.

---

## Phase 5: User Story 3 — Backend deliverable and verification (Priority: P1)

**Goal**: README, SDD, OpenAPI exposure, Compose docs, AI narrative (spec US3, FR-012–017, SC-004).

**Independent Test**: Clean clone → documented commands → tests green (US3 scenario 2).

### Implementation for User Story 3

- [ ] T053 [P] [US3] Create root `README.md` with build, run, test, Compose, anonymous cURL, Demo UUID table
- [ ] T054 [P] [US3] Add **AI Collaboration Narrative** section to `README.md` (FR-016)
- [ ] T055 [US3] Author `docs/system-design.md` (P-4): architecture, booking TX, concurrency, UUID tie-break vs spec, idempotency, NFR, Keycloak optional path
- [ ] T056 [P] [US3] Export or link OpenAPI from springdoc; sync with `specs/001-unified-service-scheduler/contracts/openapi.yaml` if drifted
- [ ] T057 [P] [US3] Add cURL examples under `README.md` referencing `DemoIds` and quickstart.md scenarios
- [ ] T058 [US3] Restrict Actuator exposure (health/readiness public only) in `application.yml` per plan
- [ ] T059 [US3] Verify `./gradlew test` full suite on clean DB (SC-004 rehearsal)
- [ ] T060 [US3] Optional: video outline in `docs/video-outline.md` (not gated by CI)

**Checkpoint**: Submission-ready baseline per plan Phase 4 (US4/US5 explicitly out of scope).

---

## Phase 6: Polish & Cross-Cutting

**Purpose**: Observability, hygiene, contract polish (plan Phase 5 optional — Keycloak demo only if time).

- [ ] T061 [P] Structured JSON logging config in `src/main/resources/logback-spring.xml`
- [ ] T062 [P] Align generated OpenAPI with committed `specs/001-unified-service-scheduler/contracts/openapi.yaml`
- [ ] T063 Run manual validation against [quickstart.md](./quickstart.md) scenarios 1–7; note gaps in README
- [ ] T064 [P] SDD appendix: defer US4/US5, turnover buffer, gateway rate limits (spec Nice to Have)
- [ ] T065 [P] Optional Keycloak realm export + README JWT path (not required for CI; plan grill)

---

## Dependencies & Execution Order

### Phase dependencies

1. **Phase 1** → **Phase 2** (blocks all stories)
2. **Phase 3 (US1)** → recommended before **Phase 4 (US2)** for shared services (can overlap after T021)
3. **Phase 5 (US3)** after US1+US2 core tests pass
4. **Phase 6** last

### User story dependencies

| Story | Depends on | Independent test |
|-------|------------|------------------|
| US1 | Phase 2 | Booking ITs + DemoIds seed |
| US2 | Phase 2; reuses eligibility/overlap | Availability ITs |
| US3 | US1+US2 green tests | README + full `./gradlew test` |

### Parallel opportunities

- **Phase 1**: T005–T008 in parallel after T004
- **Phase 2**: T015–T020 entities [P]; T026–T027 unit tests [P]
- **US1**: T029–T034 tests [P] before T035–T041 (TDD: write tests, see failures, implement)
- **US2**: T044–T047 [P] before T048–T050
- **US3**: T053–T054, T056–T057 [P]

### Parallel example: US1 tests (kickoff)

```text
T029 BookingHappyPathIT
T030 BookingValidationIT
T031 BookingCustomerResolutionIT
T032 ConcurrentBookingIT
T033 BookingIdempotencyIT
T034 AutoAssignTieBreakTest
```

---

## Implementation strategy

### MVP (minimum shippable for Keyloop core)

1. Complete Phase 1–2
2. Complete Phase 3 (US1) including **T032** concurrency and **T033** idempotency
3. Stop and validate against quickstart 1, 2, 4, 5, 7

### Incremental (recommended per plan)

1. Phase 1–2 → foundation
2. Phase 3 US1 → concurrency + idempotency
3. Phase 4 US2 → availability
4. Phase 5 US3 → README + SDD + reviewer path
5. Phase 6 as time allows

### Suggested MVP scope

**US1 only** after Foundational — proves Scenario A booking + concurrency; add US2 before external demo.

---

## Notes

- Package root: `com.appointmentscheduler` (plan.md)
- Cite field constraints from [data-model.md](./data-model.md) in entity/migration tasks — do not duplicate prose in code
- US4, US5, turnover buffer, gateway rate limiting: **no tasks** (spec Nice to Have)
- Reviewer checklists: [checklists/README.md](./checklists/README.md)
- **Task board (HTML)**: [tasks-board.html](./tasks-board.html) — interactive status (localStorage); canonical checkboxes remain in this file