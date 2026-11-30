# Tasks: Unified Service Scheduler (Keyloop Scenario A)

**Input**: [spec.md](./spec.md) · [plan.md](./plan.md) · [data-model.md](./data-model.md) · [contracts/openapi.yaml](./contracts/openapi.yaml) · [research.md](./research.md) · [quickstart.md](./quickstart.md)

**Multi-agent**: **Every task has exactly one track** — [task-tracks.md](./task-tracks.md). Sessions: [implementation-sessions.md](./implementation-sessions.md). **TEST before IMPL** per slice.

**Business slices**: Pick **one row** in [business-slices.md](./business-slices.md) (**S20**, **S30**, …) per agent — smallest business outcome; tasks below are grouped by engineering phase.

**Organization**: **Phase 0 gates** → Setup → Foundation → **(TEST then IMPL)** per story → Verify → DOC/INFRA.

**SDLC review**: [tasks-sdlc-business-review.md](./tasks-sdlc-business-review.md) · **Slices**: [business-slices.md](./business-slices.md) · **Pick next session**: [implementation-sequence.md](./implementation-sequence.md).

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

- [ ] T086 [GATE] Checklists [api-booking.md](./checklists/api-booking.md) + [persistence.md](./checklists/persistence.md) — **before T023**
- [ ] T115 [GATE] Spot-check [security-auth.md](./checklists/security-auth.md) + [deliverables.md](./checklists/deliverables.md) — **before T056**

---

## Phase 1: Setup [INFRA / TEST harness]

### Implementation & infrastructure

- [ ] T001 [INFRA] Gradle wrapper + `settings.gradle.kts`
- [ ] T002 [INFRA] `build.gradle.kts` (Java 21, Spring Boot 3.5.x, JPA, Flyway, PG, Actuator, Micrometer, springdoc, Testcontainers, JUnit 5, REST Assured, OAuth2 RS)
- [ ] T003 [INFRA] `AppointmentSchedulerApplication.java`
- [ ] T004 [INFRA] `application.yml` + `application-test.yml`
- [ ] T005 [INFRA] [P] `docker-compose.yml` (Postgres 16; optional Keycloak profile)
- [ ] T006 [INFRA] [P] `.gitignore` (no `.env` committed)
- [ ] T007 [INFRA] [P] `OpenApiConfig.java` for `/api/v1`

### Test infrastructure

- [ ] T008 [INFRA] [P] `AbstractIntegrationTest.java` + Testcontainers PostgreSQL

---

## Phase 2: Foundation

### Implementation & infrastructure

- [ ] T009 [INFRA] Flyway `V1__schema.sql` per [data-model.md](./data-model.md) — include `appointment.status` `CONFIRMED`|`CANCELLED` (satisfies **T067** when verified)
- [ ] T010 [INFRA] `V2__demo_seed.sql` fixed demo UUIDs
- [ ] T011 [INFRA] `DemoIds.java` test constants
- [ ] T012 [INFRA] [P] `DealershipEntity` …
- [ ] T013 [INFRA] [P] `CustomerEntity`, `VehicleEntity`
- [ ] T014 [INFRA] [P] Skill / service_type junction entities
- [ ] T015 [INFRA] [P] `TechnicianEntity`, `ServiceBayEntity`
- [ ] T016 [INFRA] [P] `AppointmentEntity`, `BookingIdempotencyEntity`
- [ ] T017 [INFRA] Spring Data repositories (eligibility, overlap, locks)
- [ ] T018 [IMPL] `IntervalOverlap.java` ([start, end))
- [ ] T019 [IMPL] [P] `EligibilityRules.java`
- [ ] T020 [IMPL] `SchedulingPolicy.java` (FR-010a)
- [ ] T021 [IMPL] `SchedulingExceptionHandler` + `ProblemDetailFactory`
- [ ] T022 [IMPL] `SecurityConfig` (optional JWT, 401, mockJwt)

### Tests (after T018–T020)

- [ ] T023 [TEST] [P] `IntervalOverlapTest`
- [ ] T024 [TEST] [P] `SchedulingPolicyTest` — include **SK-02**: qualified tech + skill-gated `serviceTypeId`; tech missing one skill → no pair
- [ ] T112 [TEST] [P] `EligibilityRulesTest` — **SK-01**: `hasAllSkills` / technician–service_type skill matrix (no Spring)
- [ ] T025 [TEST] `FlywayMigrationIT` — **SK-08**: seed has ≥2 techs, skill-gated service type, `service_type_skill` + `technician_skill` rows

**Checkpoint**: `./gradlew bootRun`; Flyway + T025 green.

---

## Phase 3: US1 — Book [TEST → IMPL → VERIFY]

### Tests (session before implementation)

- [ ] T026 [TEST] [P] [US1] `BookingHappyPathIT` — include **SK-04**: book skill-gated `serviceTypeId` with qualified tech (diesel demo)
- [ ] T027 [TEST] [P] [US1] `BookingValidationIT` — together-or-neither; refs (**SK-07** partial; full dealer/bay in T078)
- [ ] T113 [TEST] [P] [US1] `BookingSkillRejectionIT` — **SK-03** US1 #8: skill-gated type, no qualified tech → reject
- [ ] T028 [TEST] [P] [US1] `BookingCustomerResolutionIT`
- [ ] T029 [TEST] [P] [US1] `ConcurrentBookingIT` (SC-006)
- [ ] T030 [TEST] [P] [US1] `BookingIdempotencyIT`
- [ ] T031 [TEST] [P] [US1] `BookingIdempotencyConcurrentIT`
- [ ] T032 [TEST] [P] [US1] `AutoAssignTieBreakTest`
- [ ] T077 [TEST] [P] [US1] `BookingAdjacentSlotsIT` — adjacent intervals on same tech/bay (spec edge)
- [ ] T078 [TEST] [P] [US1] Extend `BookingValidationIT` — **SK-07** wrong dealership (US1 #4), bay unsupported (US1 #9)

### Implementation (separate session(s))

- [ ] T033 [IMPL] [US1] `CustomerResolver` (FR-006a)
- [ ] T034 [IMPL] [US1] `ResourcePairResolver`
- [ ] T035 [IMPL] [US1] `BookAppointmentService` (plan TX steps)
- [ ] T036 [IMPL] [US1] Pessimistic lock + overlap SQL in repositories
- [ ] T037 [IMPL] [US1] `IdempotencyService`
- [ ] T038 [IMPL] [P] [US1] REST DTOs per openapi
- [ ] T039 [IMPL] [US1] `AppointmentController` POST + `Idempotency-Key`
- [ ] T040 [IMPL] [US1] Micrometer `booking.conflicts`

### Verify

- [ ] T041 [VERIFY] [US1] `./gradlew test --tests '*booking*'` green — quickstart 2, 4, 5, 7

---

## Phase 4: US2 — Availability [TEST → IMPL → VERIFY]

### Tests

- [ ] T042 [TEST] [P] [US2] `AvailabilityRangeIT` — **SK-06**: include skill-gated `serviceTypeId` in at least one case
- [ ] T043 [TEST] [P] [US2] `AvailabilityCheckIT` — **SK-06**: `bookable: false` when no tech has all skills
- [ ] T114 [TEST] [P] [US2] `AvailabilitySkillGatedIT` — **SK-05**: slots empty/false when only unqualified techs exist
- [ ] T044 [TEST] [P] [US2] `AvailabilityRangeLimitIT`
- [ ] T045 [TEST] [P] [US2] `AvailabilityStaleCheckIT`

### Implementation

- [ ] T046 [IMPL] [US2] `SlotGrid.java`
- [ ] T047 [IMPL] [US2] `FindAvailabilityService` (uses `SchedulingPolicy` only)
- [ ] T048 [IMPL] [US2] `AvailabilityController`

### Verify

- [ ] T049 [VERIFY] [US2] `./gradlew test --tests '*availability*'` — quickstart 1, 3, 6

---

## Phase 5: US3 — Deliverables [DOC / IMPL / VERIFY]

- [ ] T050 [DOC] [P] [US3] Root `README.md` (build/run/test, Demo UUIDs)
- [ ] T051 [DOC] [P] [US3] AI Collaboration Narrative
- [ ] T052 [DOC] [US3] Finalize `docs/system-design.md` — link [gateway-rate-limit.md](../../docs/gateway-rate-limit.md) (**T098**)
- [ ] T053 [IMPL] [US3] springdoc ↔ committed openapi
- [ ] T054 [DOC] [P] [US3] README cURL + quickstart
- [ ] T055 [IMPL] [US3] Actuator health/readiness only public
- [ ] T076 [TEST] [P] [US3] `ProblemDetailsIT` (SC-005) — after **T021** / **T039** IMPL; **before T056**
- [ ] T056 [VERIFY] [US3] Full `./gradlew test` (SC-004) — requires **T115**
- [ ] T057 [DOC] [US3] Optional `docs/video-outline.md`

---

## Phase 6: Polish

- [ ] T058 [IMPL] [P] `logback-spring.xml` JSON
- [ ] T059 [VERIFY] [P] OpenAPI contract alignment
- [ ] T060 [VERIFY] Manual quickstart **1–11**
- [ ] T061 [IMPL] [P] Optional Keycloak realm + README JWT path

---

## Phase 7: US6 — Cancel [TEST → IMPL → VERIFY]

### Tests

- [ ] T062 [TEST] [P] [US6] `CancelAppointmentIT` (book → GET → cancel → slot released)
- [ ] T063 [TEST] [P] [US6] `CancelAppointmentRulesIT`

### Implementation

- [ ] T064 [IMPL] [US6] `CancelAppointmentService`
- [ ] T065 [IMPL] [US6] `GET /appointments/{id}`
- [ ] T066 [IMPL] [US6] `POST …/cancel`
- [ ] T067 [VERIFY] [US6] Confirm `CANCELLED` in **T009** schema/entity — no migration if already in V1

### Verify

- [ ] T068 [VERIFY] [US6] `./gradlew test --tests '*Cancel*'` — quickstart 8

---

## Phase 8: US7 — Reschedule [TEST → IMPL → VERIFY]

### Tests

- [ ] T069 [TEST] [P] [US7] `RescheduleAppointmentIT`
- [ ] T070 [TEST] [P] [US7] `RescheduleConflictIT` (SC-008)

### Implementation

- [ ] T071 [IMPL] [US7] `RescheduleAppointmentService` (exclude self from overlap)
- [ ] T072 [IMPL] [US7] `POST …/reschedule` + DTO
- [ ] T073 [IMPL] [P] [US7] OpenAPI sync for cancel/reschedule/GET
- [ ] T074 [DOC] [US7] README cURL cancel/reschedule (if not T054)

### Verify

- [ ] T075 [VERIFY] [US7] `./gradlew test --tests '*Reschedule*'` — quickstart 9

---

## Phase 9: Quality & platform

### Tests

- [ ] T079 [TEST] [P] [US1] `LockTimeoutIT`
- [ ] T081 [TEST] [P] `ObservabilitySmokeIT`

### Implementation

- [ ] T080 [IMPL] [US1] `IdempotencyPurgeJob` — after **T030/T037**

### Infrastructure / doc

- [ ] T082 [INFRA] [P] Compose `app` service + Dockerfile
- [ ] T083 [INFRA] [P] `.github/workflows/ci.yml`
- [ ] T084 [INFRA] [P] CI OpenAPI contract check
- [ ] T085 [DOC] [P] Regenerate `tasks-board.html`

---

## Phase 10: Discovery [TEST → IMPL]

### Tests

- [ ] T111 [TEST] [P] [US2] `DealershipGetIT` (FR-021)
- [ ] T088 [TEST] [P] [US2] `DealershipServiceTypesIT` (FR-022)
- [ ] T089 [TEST] [P] [US3] `AppointmentListIT` (FR-023)

### Implementation (after matching TEST)

- [ ] T087 [IMPL] [US2] `GET /dealerships/{id}` + `DealershipController`
- [ ] T106 [IMPL] [US2] `GET …/service-types` (after **T088**)
- [ ] T107 [IMPL] [US3] `GET /appointments` list (after **T089**)

**Order**: **T111** → **T087**; **T088** → **T106**; **T089** → **T107**.

---

## Phase 11: P4 hardening [TEST → IMPL]

### Tests

- [ ] T090 [TEST] [P] [US6] `CancelPolicyIT`
- [ ] T091 [TEST] [P] [US7] `RescheduleCancelledIT`
- [ ] T092 [TEST] [P] [US7] `ConcurrentRescheduleIT`
- [ ] T093 [TEST] [P] [US6] `ConcurrentCancelBookIT`
- [ ] T094 [TEST] [P] [US6] `CancelIdempotencyIT` (FR-018b)

### Implementation (after T094 TEST)

- [ ] T108 [IMPL] [US6] Cancel `Idempotency-Key` in `CancelAppointmentService`

---

## Phase 12: Backlog [TEST → IMPL / DOC]

### Tests

- [ ] T095 [TEST] [P] [US4] `OAuthScopeIT`

### Implementation

- [ ] T109 [IMPL] [US4] OAuth scopes + springdoc PKCE (extends **T061**)

### Tests

- [ ] T096 [TEST] [US5] `AdminResourceIT` (happy path + cross-dealership deny)

### Implementation

- [ ] T110 [IMPL] [US5] Admin CRUD stub APIs (document non-gating in SDD)

### Doc (done in repo)

- [x] T098 [DOC] [P] `docs/gateway-rate-limit.md` — committed; link from **T052**

---

## Phase 13: Shop realism [slice S80–S83]

**Order**: seed → domain unit → policy IMPL → integration.

### Infrastructure

- [ ] T099 [INFRA] [P] Flyway `V3__opening_hours.sql` + entity + seed (FR-024)

### Domain + unit tests (TEST after T100)

- [ ] T100 [IMPL] [P] `ShopHours.java` domain
- [ ] T101 [TEST] [US2] `ShopHoursTest` + `SchedulingPolicyHoursTest` — **after T100**; no HTTP

### Policy + integration

- [ ] T105 [IMPL] [US2] `SchedulingPolicy` + shop hours (FR-024) — **after T101**
- [ ] T102 [IMPL] [US2] Turnover in `SchedulingPolicy` (FR-025) — **after T105**
- [ ] T103 [TEST] [P] [US2] `OpeningHoursIT` + `TurnoverBufferIT` — quickstart **11**; **after T102**

### Doc

- [ ] T104 [DOC] [US3] README / positioning / production-hardening links

**Depends**: **T020**; recommended after **T049**. CI profile: `turnover-minutes: 0` optional.

---

## Dependencies & execution

1. **Phase 0**: **T086** before **T023**; **T115** before **T056**
2. Per story: **all TEST tasks** → **IMPL tasks** → **VERIFY**
3. **US1 tests** include **T077**, **T078**, **T113** before **T041**
4. **T076** after book API exists; before **T056**
5. **T020** before **T035**, **T047**, **T105**
6. Discovery pairs: Phase 10 **Order**
7. **T094** → **T108**; **T095** → **T109**; **T096** → **T110**
8. P4 Phases 7–8 before Phase 11

### Keyloop path (sessions)

```text
T086 → P1 → P2 (IMPL→TEST) → P3 TEST (incl. T077,T078,T113) → P3 IMPL → T041
→ P4 → T049 → P5 (incl. T076) → T115 → T056 → optional P13/P4 product
```

---

## Notes

- **114 tasks**: **T001–T115** with **T097** reserved; **T098** done in design repo. Skill map: [skill-test-coverage.md](./skill-test-coverage.md).
- Board: **T085** after task edits.