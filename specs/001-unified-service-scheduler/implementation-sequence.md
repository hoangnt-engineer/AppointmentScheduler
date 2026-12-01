# Implementation sequence & session tickets

**Audience**: Agents and humans picking the **next** unit of work.

**Canon**: Task text in [tasks.md](./tasks.md) · Tracks in [task-tracks.md](./task-tracks.md) · Rules in [implementation-sessions.md](./implementation-sessions.md) · Business units in [business-slices.md](./business-slices.md).

**Agent picker (HTML)**: [sequence-board.html](./sequence-board.html) — next SEQ + copy/paste prompt · regen `.\_gen_sequence_board.ps1` after `tasks.md` edits.

**Pick rule**: Take the **lowest sequence number** below whose **prerequisites** are all `[x]` in `tasks.md`. One row = **one session** (one track). Do not mix TEST and IMPL in one session unless tasks share the same track and `[P]` bundle.

---

## 1. How to start a session

```text
1. Open this file → §2 queue → first row with open prerequisites.
2. Copy §4 handoff prompt; fill Session id + Task ids + Track.
3. Read links in the ticket (spec, plan, openapi, quickstart steps).
4. Work only in paths allowed for that Track (implementation-sessions.md).
5. Exit: run Verify command; check [x] in tasks.md; paste handoff template.
```

| Track | May edit | Must not edit |
|-------|----------|----------------|
| GATE | checklists, `tasks.md` | `src/**` |
| INFRA | build, compose, `src/main` entities/repos/migrations as task says | story use-cases unless task says |
| IMPL | `src/main/**`, Flyway when task says | `src/test/**` (except enabling `@Disabled` you own) |
| TEST | `src/test/**`, test `application-test.yml` | `src/main/**` |
| VERIFY | fix only if slice broken | new features |
| DOC | `docs/**`, `README.md`, specs | production logic |

---

## 2. Master sequence (implementation order)

**Keyloop minimum** = rows **001–024** (through **T056**). Optional rows **025+**.

| Seq | Session | Track | Task IDs | Prerequisites (all done) | Slice(s) | Verify / gate |
|-----|---------|-------|----------|---------------------------|----------|---------------|
| **001** | P0-GATE-A | GATE | T086 | — | S00 gate | ✓ checklists signed 2026-11-30 |
| **002** | P1-INFRA-A | INFRA | T001–T004 | 001 | S00 | `./gradlew bootRun` starts (may fail until T009) |
| **003** | P1-INFRA-B | INFRA | T005–T008 | 002 | S01 | `./gradlew testClasses` |
| **004** | P2-INFRA-SCHEMA | INFRA | T009–T011 | 003 | S02 | Flyway migrates; `DemoIds` compiles |
| **005** | P2-INFRA-JPA | INFRA | T012–T017 | 004 | S03 | App context loads |
| **006** | P2-IMPL-WEB-SEC | IMPL | T021–T022 | 004 | S13–S14 | 401 on bad JWT; ProblemDetail bean |
| **007** | P2-IMPL-DOMAIN | IMPL | T018–T020 | 005 | S10–S12 | pure domain compiles |
| **008** | P2-TEST-UNIT-A | TEST | T023,T024,T112 | 007 | S10–S11 | `./gradlew test --tests '*IntervalOverlap*','*SchedulingPolicy*','*Eligibility*'` |
| **009** | P2-TEST-IT | TEST | T025 | 004,005 | S15 | `./gradlew test --tests '*Flyway*'` |
| **010** | P3-US1-TEST-A | TEST | T026,T027,T113 | 008,009 | S20–S21 | `./gradlew testClasses` |
| **011** | P3-US1-TEST-B | TEST | T029–T031 | 010 | S23–S24 | `./gradlew testClasses` |
| **012** | P3-US1-TEST-C | TEST | T032,T077,T078 | 010 | S25,S91,S21c | `./gradlew testClasses` |
| **013** | P3-US1-IMPL-A | IMPL | T033–T036 | 010–012 | S20,S23 | enable booking ITs |
| **014** | P3-US1-IMPL-B | IMPL | T037–T040 | 011,013 | S24,S27 | POST `/appointments` works |
| **015** | P3-US1-VERIFY | VERIFY | T041 | 013,014 | S28 | `./gradlew test --tests '*booking*'` |
| **016** | P4-US2-TEST | TEST | T042–T045,T114 | 015 | S30–S33 | `./gradlew testClasses` |
| **017** | P4-US2-IMPL | IMPL | T046–T048 | 016 | S30–S31 | availability endpoints |
| **018** | P4-US2-VERIFY | VERIFY | T049 | 017 | S34 | `./gradlew test --tests '*availability*'` |
| **019** | P5-DOC-A | DOC | T050,T051,T054 | 018 | S40 | README build section |
| **020** | P5-DOC-B | DOC | T052 | 019 | S41 | SDD complete; link T098 doc |
| **021** | P5-IMPL-OPS | IMPL | T053,T055 | 018 | S42 | actuator public only |
| **022** | P5-TEST-SC005 | TEST | T076 | 014,021 | S90 | `./gradlew test --tests '*ProblemDetails*'` |
| **023** | P0-GATE-B | GATE | T115 | 019–022 | S43 gate | ✓ checklists + IT smoke 2026-12-01 |
| **024** | P5-VERIFY-SHIP | VERIFY | T056 | 023 | S43 | `./gradlew test` (SC-004) |
| **025** | P6-POLISH | MIXED | T058–T061 | 024 | S95 partial | T060 quickstart 1–11 |
| **026** | P7-US6-TEST | TEST | T062–T063 | 024 | S60–S61 | `./gradlew testClasses` |
| **027** | P7-US6-IMPL | IMPL | T064–T067 | 026 | S62–S63 | cancel flow |
| **028** | P7-US6-VERIFY | VERIFY | T068 | 027 | — | `./gradlew test --tests '*Cancel*'` |
| **029** | P8-US7-TEST | TEST | T069–T070 | 028 | S70–S71 | `./gradlew testClasses` |
| **030** | P8-US7-IMPL | IMPL | T071–T074 | 029 | S71–S72 | reschedule |
| **031** | P8-US7-VERIFY | VERIFY | T075 | 030 | — | `./gradlew test --tests '*Reschedule*'` |
| **032** | P9-TEST | TEST | T079,T081 | 015 | S93,S95 | concurrency / observability ITs |
| **033** | P9-IMPL-INFRA | IMPL/INFRA | T080,T082–T084 | 024,032 | S94,S96 | Compose app; CI green |
| **034** | P9-DOC | DOC | T085 | any task edit | — | regen `tasks-board.html` |
| **035** | P10-DISC-1 | TEST→IMPL | T111→T087 | 018 | S50 | dealership GET |
| **036** | P10-DISC-2 | TEST→IMPL | T088→T106 | 035 | S51 | service-types |
| **037** | P10-DISC-3 | TEST→IMPL | T089→T107 | 035 | S52 | appointment list |
| **038** | P11-P4-TEST | TEST | T090–T094 | 028 | S97 | P4 cancel tests |
| **039** | P11-P4-IMPL | IMPL | T108 | 038 | S97 | cancel idempotency |
| **040** | P12-OAUTH | TEST→IMPL | T095→T109 | 024 | S100 | optional |
| **041** | P12-ADMIN | TEST→IMPL | T096→T110 | 024 | S101 | optional |
| **042** | P13-SHOP | ordered | T099→T100→T101→T105→T102→T103→T104 | 018 | S80–S83 | quickstart **11** |
| **043** | P6-DOC-OPT | DOC | T057 | 024 | — | video outline optional |

**Parallelism**: Within one seq row, tasks marked `[P]` in `tasks.md` may split across agents **only if they touch different files** (see implementation-sessions.md). Never parallelize two IMPL tasks on `BookAppointmentService` without coordination.

---

## 3. Sequence diagram (Keyloop path)

```mermaid
flowchart TD
  G1[T086 GATE] --> P1[Phase 1 INFRA T001-T008]
  P1 --> P2[Phase 2 Schema + Domain T009-T025]
  P2 --> T3[Phase 3 US1 TEST T026-T078 T113]
  T3 --> I3[Phase 3 US1 IMPL T033-T040]
  I3 --> V1[T041 VERIFY]
  V1 --> T4[Phase 4 US2 TEST+IMPL]
  T4 --> V2[T049 VERIFY]
  V2 --> P5[Phase 5 DOC + OPS T050-T055]
  P5 --> T76[T076 ProblemDetailsIT]
  T76 --> G2[T115 GATE]
  G2 --> SHIP[T056 full test]
  SHIP --> OPT[Optional P13 P7-P12 P9]
```

**Text equivalent**:

```text
T086 → T001-T008 → T009-T025 → [T026-T032,T077,T078,T113 TEST]
  → T033-T040 IMPL → T041
  → T042-T048 → T049
  → T050-T055 → T076 → T115 → T056
  → optional: T058-T061, T062-T075, T079-T084, T087-T114, T099-T104
```

---

## 4. Session ticket template (per pick)

Copy and fill for **your** seq row:

```text
SEQUENCE: ___
SESSION: ___
TRACK: GATE | INFRA | IMPL | TEST | VERIFY | DOC
TASK IDS: T___
PREREQS MET: (list seq numbers completed)

READ FIRST:
- tasks.md rows for task ids
- plan.md (booking TX if US1)
- data-model.md (if INFRA schema)
- contracts/openapi.yaml (if REST)
- quickstart.md steps: ___
- user-flows: F___

SCOPE:
- Create/change: (paths)
- Out of scope: (other track paths)

ACCEPTANCE:
- (from tasks.md + slice in business-slices.md)

VERIFY:
- (command from §2 table)

HANDOFF:
Slice: S___
Done: ...
Next seq: ___
```

---

## 5. Detailed tickets (Keyloop path, seq 001–024)

### SEQ-001 — P0-GATE-A (T086)

| Field | Value |
|-------|--------|
| **Track** | GATE |
| **Read** | [checklists/api-booking.md](./checklists/api-booking.md), [checklists/persistence.md](./checklists/persistence.md), [checklists/idempotency-scheduling-policy.md](./checklists/idempotency-scheduling-policy.md), [spec.md](./spec.md) US1–US3 |
| **Do** | Walk checklists; note gaps as issues or spec updates — **no Java** |
| **Done when** | PR/agent summary states checklist pass or explicit waivers |
| **Blocks** | Any **TEST** from T023 onward |

### SEQ-002 — P1-INFRA-A (T001–T004)

| Field | Value |
|-------|--------|
| **Track** | INFRA |
| **Outputs** | Gradle wrapper, `build.gradle.kts`, `AppointmentSchedulerApplication`, `application.yml` + test profile |
| **Verify** | `./gradlew build` (tests may be empty) |
| **Ref** | [plan.md](./plan.md) Technical Context |

### SEQ-003 — P1-INFRA-B (T005–T008)

| Field | Value |
|-------|--------|
| **Track** | INFRA |
| **Outputs** | `docker-compose.yml`, `.gitignore`, `OpenApiConfig`, `AbstractIntegrationTest` + Testcontainers |
| **Verify** | `./gradlew testClasses` |

### SEQ-004 — P2-INFRA-SCHEMA (T009–T011)

| Field | Value |
|-------|--------|
| **Track** | INFRA |
| **Outputs** | `V1__schema.sql`, `V2__demo_seed.sql`, `DemoIds.java` |
| **Read** | [data-model.md](./data-model.md) — all tables, `appointment.status` CONFIRMED\|CANCELLED |
| **Verify** | `./gradlew flywayMigrate` or boot + T025 later |

### SEQ-005 — P2-INFRA-JPA (T012–T017)

| Field | Value |
|-------|--------|
| **Track** | INFRA |
| **Outputs** | JPA entities + repos (eligibility, overlap, lock queries stubbed) |
| **Package** | `adapter.out.persistence` per [plan.md](./plan.md) layering |

### SEQ-006 — P2-IMPL-WEB-SEC (T021–T022)

| Field | Value |
|-------|--------|
| **Track** | IMPL |
| **Outputs** | `SchedulingExceptionHandler`, `ProblemDetailFactory`, `com.appointmentscheduler.config.SecurityConfig` (optional JWT) |
| **Flow** | [user-flows](./user-flows-and-edge-cases.md) E1–E2 |

### SEQ-007 — P2-IMPL-DOMAIN (T018–T020)

| Field | Value |
|-------|--------|
| **Track** | IMPL |
| **Outputs** | `IntervalOverlap`, `EligibilityRules`, `SchedulingPolicy` (FR-010a) |
| **Rule** | No Spring in domain package |

### SEQ-008 — P2-TEST-UNIT-A (T023,T024,T112)

| Field | Value |
|-------|--------|
| **Track** | TEST |
| **Outputs** | Unit tests for overlap, policy, eligibility |
| **Skills** | [skill-test-coverage.md](./skill-test-coverage.md) SK-01, SK-02 |
| **Verify** | `./gradlew test --tests '*Overlap*','*SchedulingPolicy*','*Eligibility*'` |

### SEQ-009 — P2-TEST-IT (T025)

| Field | Value |
|-------|--------|
| **Track** | TEST |
| **Outputs** | `FlywayMigrationIT` — seed skills, techs, service types (SK-08) |
| **Verify** | `./gradlew test --tests '*Flyway*'` |

### SEQ-010 — P3-US1-TEST-A (T026,T027,T113)

| Field | Value |
|-------|--------|
| **Track** | TEST |
| **Flows** | F2 happy (T026), validation (T027), skill reject (T113 / SK-03) |
| **Quickstart** | 2, 4 (red until IMPL) |
| **Pattern** | REST Assured + Testcontainers; `@Disabled("T035")` allowed |

### SEQ-011 — P3-US1-TEST-B (T029–T031)

| Field | Value |
|-------|--------|
| **Track** | TEST |
| **Flows** | F2-16 concurrency (SC-006), idempotency H1 |
| **Quickstart** | 4, 7 |
| **Outputs** | `ConcurrentBookingIT`, `BookingIdempotencyIT`, concurrent idempotency variant |

### SEQ-012 — P3-US1-TEST-C (T032,T077,T078)

| Field | Value |
|-------|--------|
| **Track** | TEST |
| **Flows** | F2-26 tie-break; F2-25 idempotency after **409**; adjacent intervals; dealership/bay validation (SK-07) |
| **Note** | Skill cases stay in **T113**, not T078 |

### SEQ-013 — P3-US1-IMPL-A (T033–T036)

| Field | Value |
|-------|--------|
| **Track** | IMPL |
| **Read** | plan.md **Booking transaction** steps 1–8 |
| **Outputs** | `CustomerResolver`, `ResourcePairResolver`, `BookAppointmentService`, lock + overlap in repos |
| **Done when** | T026–T029 ITs enabled and green (others may follow in 014) |

### SEQ-014 — P3-US1-IMPL-B (T037–T040)

| Field | Value |
|-------|--------|
| **Track** | IMPL |
| **Outputs** | Idempotency service, DTOs, `AppointmentController`, `booking.conflicts` metric |
| **Read** | [contracts/openapi.yaml](./contracts/openapi.yaml) POST appointments |

### SEQ-015 — P3-US1-VERIFY (T041)

| Field | Value |
|-------|--------|
| **Track** | VERIFY |
| **Command** | `./gradlew test --tests '*booking*'` |
| **Manual** | [quickstart.md](./quickstart.md) steps 2, 4, 5, 7 |

### SEQ-016 — P4-US2-TEST (T042–T045,T114)

| Field | Value |
|-------|--------|
| **Track** | TEST |
| **Flows** | F1 range/check; stale check; skill-gated slots (T114) |
| **Quickstart** | 1, 3, 6 |

### SEQ-017 — P4-US2-IMPL (T046–T048)

| Field | Value |
|-------|--------|
| **Track** | IMPL |
| **Rule** | `FindAvailabilityService` uses **SchedulingPolicy only** (no duplicate rules) |
| **Outputs** | `SlotGrid`, service, `AvailabilityController` |

### SEQ-018 — P4-US2-VERIFY (T049)

| Field | Value |
|-------|--------|
| **Track** | VERIFY |
| **Command** | `./gradlew test --tests '*availability*'` |

### SEQ-019–021 — P5 deliverables (T050–T055)

| Session | Tasks | Acceptance |
|---------|-------|------------|
| 019 DOC-A | T050,T051,T054 | README build/run/demo UUIDs; cURL examples |
| 020 DOC-B | T052 | `docs/system-design.md` + link `docs/gateway-rate-limit.md` |
| 021 IMPL-OPS | T053,T055 | springdoc matches openapi; actuator health only public |

### SEQ-022 — P5-TEST-SC005 (T076)

| Field | Value |
|-------|--------|
| **Track** | TEST |
| **Outputs** | `ProblemDetailsIT` — stable `type`/`title` for validation, 409, 401 |
| **Ref** | SC-005 in [spec.md](./spec.md) |

### SEQ-023 — P0-GATE-B (T115)

| Field | Value |
|-------|--------|
| **Track** | GATE |
| **Read** | [checklists/deliverables.md](./checklists/deliverables.md), [checklists/security-auth.md](./checklists/security-auth.md), [checklists/project-readiness.md](./checklists/project-readiness.md) |
| **Verify (2026-12-01)** | Checklists all `[x]`; `./gradlew test --tests '*booking*'`, `*availability*`, `*ProblemDetails*`, `actuatorPublicOnly` green |
| **Blocks** | **T056** |

### SEQ-024 — P5-VERIFY-SHIP (T056)

| Field | Value |
|-------|--------|
| **Track** | VERIFY |
| **Command** | `./gradlew test` entire suite (SC-004) |
| **Meaning** | Keyloop Scenario A **code-complete** baseline |

---

## 6. Optional path tickets (summary)

| Seq | Focus | Task pattern | Entry condition |
|-----|-------|--------------|-----------------|
| 025 | Polish | T058–T061 | After 024 |
| 026–028 | Cancel US6 | TEST T062–T063 → IMPL → T068 | After 024 |
| 029–031 | Reschedule US7 | TEST T069–T070 → IMPL → T075 | After 028 |
| 032–033 | Platform quality | T079,T081 → T080,T082–T084 | After 015 / 024 |
| 035–037 | Discovery | Always **TEST then IMPL** per endpoint | After 018 |
| 038–039 | P4 hardening | T090–T094 → T108 | After cancel exists |
| 040–041 | Backlog | T095/T096 pairs | Optional |
| 042 | Shop realism | **T099→T100→T101→T105→T102→T103→T104** | After 018; order fixed |
| 043 | T057 | video outline | Optional |

**Phase 13 order (do not reorder)**:

```text
T099 (seed) → T100 (ShopHours) → T101 (unit TEST)
  → T105 (hours in policy) → T102 (turnover) → T103 (IT) → T104 (doc)
```

---

## 7. Slice-first alternative (business agent)

If the queue row is too large, pick **one row** from [business-slices.md](./business-slices.md) instead:

| If slice is | Run TEST task(s) first | Then IMPL | Then verify |
|-------------|------------------------|-----------|-------------|
| S23 | T029 | T035,T036 | part of T041 |
| S30 | T042,T114 | T046–T048 | T049 |
| S80 | — | T099,T100 | T101 |

Dependencies in the **Deps** column must already be complete.

---

## 8. Maintenance

When adding a task to [tasks.md](./tasks.md):

1. Assign track in [task-tracks.md](./task-tracks.md).
2. Insert a **seq row** in §2 (or sub-bullet under optional).
3. Add ticket detail if Keyloop-critical.
4. Run **T085** (regen board).

**Upstream links**: [be-scope-and-priorities.md](./be-scope-and-priorities.md) · [tasks-sdlc-business-review.md](./tasks-sdlc-business-review.md)