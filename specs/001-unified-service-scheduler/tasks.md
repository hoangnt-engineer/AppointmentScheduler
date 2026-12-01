# Tasks: Unified Service Scheduler (Keyloop Scenario A)

**Input**: [spec.md](./spec.md) · [plan.md](./plan.md) · [data-model.md](./data-model.md) · [contracts/openapi.yaml](./contracts/openapi.yaml) · [research.md](./research.md) · [quickstart.md](./quickstart.md)

**Monorepo paths**: API under `backend/` (`src/main/...` → `backend/src/main/...`). OIDC Keycloak: `authorization-server/`. Demo UI: `frontend/`.

**Multi-agent**: **Every task has exactly one track** — [task-tracks.md](./task-tracks.md). Sessions: [implementation-sessions.md](./implementation-sessions.md). **TEST before IMPL** per slice.

**Business slices**: Pick **one row** in [business-slices.md](./business-slices.md) (**S20**, **S30**, …) per agent — smallest business outcome; tasks below are grouped by engineering phase.

**Organization**: **Phase 0 gates** → Setup → Foundation → **(TEST then IMPL)** per story → Verify → DOC/INFRA.

**Tests**: **Required** — spec FR-014, SC-002, SC-006; TEST track before IMPL per [implementation-sessions.md](./implementation-sessions.md).

**Milestones**: **MVP book** = through **T041** (US1). **Keyloop-ready** = through **T056** after **T115** (US1–US3; **excludes** FR-024/025 at gate). **Shop realism (FR-024/025)** = Phase 13 after gate. **Product P4+** = Phases 7–12 optional.

**SDLC review**: [tasks-sdlc-business-review.md](./tasks-sdlc-business-review.md) · **Slices**: [business-slices.md](./business-slices.md) · **Pick next session**: [sequence-board.html](./sequence-board.html) · [implementation-sequence.md](./implementation-sequence.md).

**`tasks-board.html`**: regen via **T085** after edits.

## Format: `[ID] [Track] [P?] [Story] Description`

| Track | Edits allowed |
|-------|----------------|
| **TEST** | `src/test/**`, test fixtures only |
| **IMPL** | `src/main/**`, migrations when task says so |
| **INFRA** | build, compose, schema, entities, CI |
| **VERIFY** | run commands; fix only if slice broken |
| **DOC** / **GATE** | docs or checklists only |

---

## Phase 0: SDLC gates (before code)

- [x] T086 [GATE] Checklists [api-booking.md](./checklists/api-booking.md), [persistence.md](./checklists/persistence.md), [idempotency-scheduling-policy.md](./checklists/idempotency-scheduling-policy.md) — **before T023**
- [x] T115 [GATE] [security-auth.md](./checklists/security-auth.md), [deliverables.md](./checklists/deliverables.md), [project-readiness.md](./checklists/project-readiness.md) — **before T056**

---

## Phase 1: Setup [INFRA / TEST harness]

### Implementation & infrastructure

- [x] T001 [INFRA] Gradle wrapper + `settings.gradle.kts`
- [x] T002 [INFRA] `build.gradle.kts` (Java 21, Spring Boot 3.5.x, JPA, Flyway, PG, Actuator, Micrometer, springdoc, Testcontainers, JUnit 5, REST Assured, OAuth2 RS)
- [x] T003 [INFRA] `src/main/java/com/appointmentscheduler/AppointmentSchedulerApplication.java`
- [x] T004 [INFRA] `src/main/resources/application.yml` + `src/main/resources/application-test.yml` (`spring.jpa.open-in-view=false`, Flyway, lock timeout)
- [x] T005 [INFRA] [P] `docker-compose.yml` (Postgres 16; optional Keycloak profile)
- [x] T006 [INFRA] [P] `.gitignore` (no `.env` committed)
- [x] T007 [INFRA] [P] `src/main/java/com/appointmentscheduler/config/OpenApiConfig.java` for `/api/v1`

### Test infrastructure

- [x] T008 [INFRA] [P] `src/test/java/com/appointmentscheduler/support/AbstractIntegrationTest.java` + Testcontainers PostgreSQL
- [x] T118 [TEST] [INFRA] [P] `src/test/java/com/appointmentscheduler/support/AppointmentAssertions.java` — count `appointment` rows before/after failed book (**constitution I**, no partial row); used by **T029**, **T027**, **T045**

---

## Phase 2: Foundation

### Implementation & infrastructure

- [x] T009 [INFRA] `src/main/resources/db/migration/V1__schema.sql` per [data-model.md](./data-model.md) — all tables; `booking_idempotency.idempotency_key` PK; `appointment.status` CHECK `CONFIRMED`|`CANCELLED`; partial indexes on `CONFIRMED` overlaps
- [x] T010 [INFRA] `src/main/resources/db/migration/V2__demo_seed.sql` fixed demo UUIDs (data-model § Demo seed)
- [x] T011 [INFRA] `src/test/java/com/appointmentscheduler/support/DemoIds.java` matching V2 seed
- [X] T012 [INFRA] [P] `DealershipEntity` in `src/main/java/com/appointmentscheduler/scheduling/adapter/out/persistence/entity/DealershipEntity.java` — `dealership.id` UUID PK
- [x] T013 [INFRA] [P] `CustomerEntity`, `VehicleEntity` — `vehicle.vin` UNIQUE per `vehicle.dealership_id` (data-model § vehicle)
- [x] T014 [INFRA] [P] `SkillEntity`, `ServiceTypeEntity`, junction entities per data-model § skill / service_type / junctions
- [x] T015 [INFRA] [P] `TechnicianEntity`, `ServiceBayEntity` (FR-009 lock targets)
- [x] T016 [INFRA] [P] `AppointmentEntity`, `BookingIdempotencyEntity` — `appointment.start_at`/`end_at` CHECK `end_at > start_at`; idempotency `expires_at` NOT NULL
- [x] T017 [INFRA] Spring Data repositories under `src/main/java/com/appointmentscheduler/scheduling/adapter/out/persistence/` (eligibility, overlap, locks)
- [x] T018 [IMPL] `src/main/java/com/appointmentscheduler/scheduling/domain/IntervalOverlap.java` ([start, end))
- [x] T117 [IMPL] [P] `ServiceInterval.java` + `TechnicianBayPair.java` in `.../scheduling/domain/` — Keyloop dual-resource value types (FR-002, FR-001); covered in **T024** `SchedulingPolicyTest` after **T020**
- [x] T019 [IMPL] [P] `src/main/java/com/appointmentscheduler/scheduling/domain/EligibilityRules.java`
- [x] T020 [IMPL] `SchedulingPolicy.java` in `.../application/SchedulingPolicy.java` — **after T117**; FR-010a; book + availability query paths
- [X] T021 [IMPL] `SchedulingExceptionHandler` (`@ControllerAdvice`) + `ProblemDetailFactory` in `src/main/java/com/appointmentscheduler/scheduling/adapter/in/web/problem/`
- [x] T022 [IMPL] `src/main/java/com/appointmentscheduler/config/SecurityConfig.java` (optional JWT, 401, mockJwt)

### Tests (after T018–T020)

- [x] T023 [TEST] [P] `src/test/java/com/appointmentscheduler/scheduling/domain/IntervalOverlapTest.java`
- [x] T024 [TEST] [P] `src/test/java/com/appointmentscheduler/scheduling/application/SchedulingPolicyTest.java` — **SK-02**: qualified tech + skill-gated `serviceTypeId`; tech missing one skill → no pair
- [x] T112 [TEST] [P] `src/test/java/com/appointmentscheduler/scheduling/domain/EligibilityRulesTest.java` — **SK-01**: `hasAllSkills` / technician–service_type skill matrix (no Spring)
- [x] T025 [TEST] `src/test/java/com/appointmentscheduler/scheduling/persistence/FlywayMigrationIT.java` — **SK-08**: seed has ≥2 techs, skill-gated service type, `service_type_skill` + `technician_skill` rows

**Checkpoint**: `./gradlew bootRun`; Flyway + T025 green.

---

## Phase 3: US1 — Book [TEST → IMPL → VERIFY]

### Tests (session before implementation)

- [x] T026 [TEST] [P] [US1] `BookingHappyPathIT` in `src/test/java/com/appointmentscheduler/scheduling/booking/BookingHappyPathIT.java` — **SC-001**; **SK-04**: skill-gated `serviceTypeId` with qualified tech
- [x] T027 [TEST] [P] [US1] `BookingValidationIT` — together-or-neither; **T118** row count on rejections; (**SK-07** partial; full dealer/bay in T078)
- [x] T113 [TEST] [P] [US1] `BookingSkillRejectionIT` — **SK-03** US1 #8: skill-gated type, no qualified tech → reject
- [x] T028 [TEST] [P] [US1] `BookingCustomerResolutionIT` in `.../booking/BookingCustomerResolutionIT.java`
- [x] T116 [TEST] [P] [US1] `AuthJwtIT` in `.../booking/AuthJwtIT.java` — US1 #13, **FR-011a** invalid/expired Bearer → **401** (mockJwt)
- [x] T029 [TEST] [P] [US1] `ConcurrentBookingIT` — **SC-002**, **SC-006**; use **T118** `AppointmentAssertions.assertNoExtraAppointmentRows` on loser paths
- [x] T030 [TEST] [P] [US1] `BookingIdempotencyIT`
- [x] T031 [TEST] [P] [US1] `BookingIdempotencyConcurrentIT`
- [x] T032 [TEST] [P] [US1] `AutoAssignTieBreakTest`
- [x] T077 [TEST] [P] [US1] `BookingAdjacentSlotsIT` — adjacent intervals on same tech/bay (spec edge)
- [x] T078 [TEST] [P] [US1] Extend `BookingValidationIT` — **SK-07** wrong dealership (US1 #4), bay unsupported (US1 #9)

### Implementation (separate session(s))

- [x] T033 [IMPL] [US1] `CustomerResolver` in `src/main/java/com/appointmentscheduler/scheduling/application/CustomerResolver.java` (FR-006a)
- [x] T034 [IMPL] [US1] `ResourcePairResolver` in `.../application/ResourcePairResolver.java` (uses **T020**; UUID ascending tie-break)
- [x] T035 [IMPL] [US1] `BookAppointmentService` in `.../application/BookAppointmentService.java` — **FR-002** `ServiceTypeEntity.duration_minutes`; plan TX steps 1–9
- [x] T036 [IMPL] [US1] Pessimistic lock + overlap SQL in `.../adapter/out/persistence/` repositories (data-model § Pessimistic locking)
- [x] T037 [IMPL] [US1] `IdempotencyService` in `.../application/IdempotencyService.java` — **FR-010c**; after commit; `booking_idempotency.request_fingerprint`, `response_body` (JSONB replay)
- [x] T038 [IMPL] [P] [US1] REST DTOs in `.../adapter/in/web/dto/` per `contracts/openapi.yaml`
- [x] T039 [IMPL] [US1] `AppointmentController` POST in `.../adapter/in/web/AppointmentController.java` + `Idempotency-Key`
- [x] T040 [IMPL] [US1] Micrometer `booking.conflicts` in `BookAppointmentService` (P-1)

### Verify

- [x] T041 [VERIFY] [US1] `./gradlew test --tests '*booking*'` green — **SC-001**, **SC-002** (via **T029**); quickstart 2, 4, 5, 7; includes **T116**

---

## Phase 4: US2 — Availability [TEST → IMPL → VERIFY]

### Tests

- [x] T042 [TEST] [P] [US2] `AvailabilityRangeIT` — **SK-06**: include skill-gated `serviceTypeId` in at least one case
- [x] T043 [TEST] [P] [US2] `AvailabilityCheckIT` — **SK-06**: `bookable: false` when no tech has all skills
- [x] T114 [TEST] [P] [US2] `AvailabilitySkillGatedIT` — **SK-05**: slots empty/false when only unqualified techs exist
- [x] T044 [TEST] [P] [US2] `AvailabilityRangeLimitIT`
- [x] T045 [TEST] [P] [US2] `AvailabilityStaleCheckIT` — stale book **409**; **T118** no new row on failed POST

### Implementation

- [x] T046 [IMPL] [US2] `SlotGrid.java` in `src/main/java/com/appointmentscheduler/scheduling/domain/SlotGrid.java` (UTC midnight anchor, ceil `from`)
- [x] T047 [IMPL] [US2] `FindAvailabilityService` in `.../application/FindAvailabilityService.java` (**T020** only — FR-010a)
- [x] T048 [IMPL] [US2] `AvailabilityController` in `.../adapter/in/web/AvailabilityController.java` per openapi

### Verify

- [x] T049 [VERIFY] [US2] `./gradlew test --tests '*availability*'` — **SC-003**; quickstart 1, 3, 6 (no FR-024/025 until Phase 13)

---

## Phase 5: US3 — Deliverables [DOC / IMPL / VERIFY]

- [x] T050 [DOC] [P] [US3] Root `README.md` (build/run/test, Demo UUIDs)
- [x] T051 [DOC] [P] [US3] AI Collaboration Narrative
- [x] T052 [DOC] [US3] Finalize `docs/system-design.md` — link [gateway-rate-limit.md](../../docs/gateway-rate-limit.md) (**T098**)
- [x] T053 [IMPL] [US3] springdoc ↔ committed openapi
- [x] T054 [DOC] [P] [US3] README cURL + quickstart
- [x] T055 [IMPL] [US3] Actuator health/readiness only public
- [x] T076 [TEST] [P] [US3] `src/test/java/.../scheduling/web/ProblemDetailsIT` (SC-005) — after **T021** / **T039** IMPL; **before T056**
- [x] T056 [VERIFY] [US3] Full `./gradlew test` (SC-004) — requires **T115**
- [x] T057 [DOC] [US3] Optional `docs/video-outline.md`

---

## Phase 6: Polish

- [x] T058 [IMPL] [P] `logback-spring.xml` JSON
- [x] T059 [VERIFY] [P] OpenAPI contract alignment
- [x] T060 [VERIFY] Manual quickstart **1–10** (Keyloop gate; scenario **11** = FR-024/025 — run with **T103** after Phase 13)
- [x] T061 [IMPL] [P] Optional Keycloak realm + README JWT path

---

## Phase 7: US6 — Cancel [TEST → IMPL → VERIFY]

### Tests

- [x] T062 [TEST] [P] [US6] `CancelAppointmentIT` (book → GET → cancel → slot released)
- [x] T063 [TEST] [P] [US6] `CancelAppointmentRulesIT`

### Implementation

- [x] T064 [IMPL] [US6] `CancelAppointmentService`
- [x] T065 [IMPL] [US6] `GET /appointments/{id}`
- [x] T066 [IMPL] [US6] `POST …/cancel`
- [x] T067 [VERIFY] [US6] Confirm `CANCELLED` in **T009** schema/entity — no migration if already in V1

### Verify

- [x] T068 [VERIFY] [US6] `./gradlew test --tests '*Cancel*'` — quickstart 8

---

## Phase 8: US7 — Reschedule [TEST → IMPL → VERIFY]

### Tests

- [x] T069 [TEST] [P] [US7] `RescheduleAppointmentIT`
- [x] T070 [TEST] [P] [US7] `RescheduleConflictIT` (SC-008)

### Implementation

- [x] T071 [IMPL] [US7] `RescheduleAppointmentService` (exclude self from overlap)
- [x] T072 [IMPL] [US7] `POST …/reschedule` + DTO
- [x] T073 [IMPL] [P] [US7] OpenAPI sync for cancel/reschedule/GET
- [x] T074 [DOC] [US7] README cURL cancel/reschedule (if not T054)

### Verify

- [x] T075 [VERIFY] [US7] `./gradlew test --tests '*Reschedule*'` — quickstart 9

---

## Phase 9: Quality & platform

### Tests

- [x] T079 [TEST] [P] [US1] `LockTimeoutIT`
- [x] T081 [TEST] [P] `ObservabilitySmokeIT`

### Implementation

- [x] T080 [IMPL] [US1] `IdempotencyPurgeJob` — after **T030/T037**

### Infrastructure / doc

- [x] T082 [INFRA] [P] Compose `app` service + Dockerfile
- [x] T083 [INFRA] [P] `.github/workflows/ci.yml`
- [x] T084 [INFRA] [P] CI OpenAPI contract check
- [x] T085 [DOC] [P] Regenerate `tasks-board.html`

---

## Phase 10: Discovery [TEST → IMPL]

### Tests

- [x] T111 [TEST] [P] [US2] `DealershipGetIT` (FR-021)
- [x] T088 [TEST] [P] [US2] `DealershipServiceTypesIT` (FR-022)
- [x] T089 [TEST] [P] [US3] `AppointmentListIT` (FR-023)

### Implementation (after matching TEST)

- [x] T087 [IMPL] [US2] `GET /dealerships/{id}` + `DealershipController`
- [x] T106 [IMPL] [US2] `GET …/service-types` (after **T088**)
- [x] T107 [IMPL] [US3] `GET /appointments` list (after **T089**)

**Order**: **T111** → **T087**; **T088** → **T106**; **T089** → **T107**.

---

## Phase 11: P4 hardening [TEST → IMPL]

### Tests

- [x] T090 [TEST] [P] [US6] `CancelPolicyIT`
- [x] T091 [TEST] [P] [US7] `RescheduleCancelledIT`
- [x] T092 [TEST] [P] [US7] `ConcurrentRescheduleIT`
- [x] T093 [TEST] [P] [US6] `ConcurrentCancelBookIT`
- [x] T094 [TEST] [P] [US6] `CancelIdempotencyIT` (FR-018b)

### Implementation (after T094 TEST)

- [x] T108 [IMPL] [US6] Cancel `Idempotency-Key` in `CancelAppointmentService`

---

## Phase 12: Backlog [TEST → IMPL / DOC]

### Tests

- [x] T095 [TEST] [P] [US4] `OAuthScopeIT`

### Implementation

- [x] T109 [IMPL] [US4] OAuth scopes + springdoc PKCE (extends **T061**)

### Tests

- [x] T096 [TEST] [US5] `AdminResourceIT` (happy path + cross-dealership deny)

### Implementation

- [x] T110 [IMPL] [US5] Admin CRUD stub APIs (document non-gating in SDD)

### Doc (done in repo)

- [x] T098 [DOC] [P] `docs/gateway-rate-limit.md` — committed; link from **T052**

---

## Phase 13: Shop realism [slice S80–S83]

**Order**: seed → domain unit → policy IMPL → integration.

### Infrastructure

- [x] T099 [INFRA] [P] Flyway `src/main/resources/db/migration/V3__opening_hours.sql` + JPA entity per [data-model.md](./data-model.md) § `dealership_opening_hours` (`day_of_week`, `opens_at`, `closes_at`) + seed (FR-024)

### Domain + unit tests (TEST after T100)

- [x] T100 [IMPL] [P] `ShopHours.java` domain
- [x] T101 [TEST] [US2] `ShopHoursTest` + `SchedulingPolicyHoursTest` — **after T100**; no HTTP

### Policy + integration

- [x] T105 [IMPL] [US2] `SchedulingPolicy` + shop hours (FR-024) — **after T101**
- [x] T102 [IMPL] [US2] Turnover in `SchedulingPolicy` (FR-025) — **after T105**
- [x] T103 [TEST] [P] [US2] `OpeningHoursIT` + `TurnoverBufferIT` — quickstart **11**; **after T102**

### Doc

- [x] T104 [DOC] [US3] README / positioning / production-hardening links

**Depends**: **T020**; recommended after **T049**. CI profile: `turnover-minutes: 0` optional.

---

## Implementation strategy

### MVP (internal proof)

1. **T086** → Phases 1–2 → Phase 3 TEST → Phase 3 IMPL → **T041**

### Keyloop-ready (submission gate)

1. MVP + Phase 4 (**T049**) + Phase 5 through **T056** (after **T115**)

### Incremental product (optional)

1. Phase 6 polish → Phases 7–8 (US6/US7) → Phase 10 discovery → Phase 13 shop hours (FR-024/025)

---

## Dependencies & execution

1. **Phase 0**: **T086** before **T023**; **T115** before **T056**
2. Per story: **all TEST tasks** → **IMPL tasks** → **VERIFY**
3. **US1 tests** include **T077**, **T078**, **T113**, **T116** before **T041**
4. **T076** after book API exists; before **T056**
5. **T117** before **T020**; **T020** before **T035**, **T047**, **T105**
6. **T118** before **T027**, **T029**, **T045** (no partial `appointment` row on failed book/conflict)
7. Discovery pairs: Phase 10 **Order**
8. **T094** → **T108**; **T095** → **T109**; **T096** → **T110**
9. P4 Phases 7–8 before Phase 11

### Keyloop path (sessions)

```text
T086 → P1 → P2 (IMPL→TEST) → P3 TEST (incl. T077,T078,T113) → P3 IMPL → T041
→ P4 → T049 → P5 (incl. T076) → T115 → T056 → optional P13/P4 product
```

---

## Notes

- **117 tasks**: **T001–T118** with **T097** reserved; **T098** done in design repo. Skill map: [skill-test-coverage.md](./skill-test-coverage.md).
- Checklist index: [checklists/README.md](./checklists/README.md) (domain + **project-readiness** holism).
- Board: **T085** after task edits (`_gen_board.ps1`).

---

## Phase 14: Convergence

_Appended by `/speckit-converge` (2026-11-30; context: post-SEQ-001 / **T086**)._

**T115 gate (2026-12-01):** [security-auth.md](./checklists/security-auth.md), [deliverables.md](./checklists/deliverables.md), [project-readiness.md](./checklists/project-readiness.md) — reviewer pass; IT smoke before **T056**.

- [x] T119 [INFRA] Set `scheduling.turnover-minutes: 0` in `src/main/resources/application.yml` for Keyloop baseline; reserve **15** for Phase 13 / `quickstart` 11 profile only per **FR-025** (partial)
- [x] T120 [DOC] Update [implementation-sequence.md](./implementation-sequence.md) SEQ-001 to list [idempotency-scheduling-policy.md](./checklists/idempotency-scheduling-policy.md) with **T086** (missing)