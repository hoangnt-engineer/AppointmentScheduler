# Implementation sessions — separate TEST vs IMPL (multi-agent)

**Purpose**: Each task id is **one agent/session scope**. **TEST** sessions only touch `src/test/**` (+ test config). **IMPL** sessions touch `src/main/**`, Flyway, compose, docs as listed. Do not mix tracks in one session unless the task is tagged **MIXED**.

**Canon**: [tasks.md](./tasks.md) (checkboxes) · **Sequence & tickets**: [implementation-sequence.md](./implementation-sequence.md) (**start here to pick work**) · **Smallest scope**: [business-slices.md](./business-slices.md) · Flows: [user-flows-and-edge-cases.md](./user-flows-and-edge-cases.md) · Board: [tasks-board.html](./tasks-board.html)

---

## Session contract

### Entry (every session)

1. Read this file → find **your session id** (or single **T0xx** + its **Track**).
2. `git status` clean or on feature branch per repo rules.
3. Run `./gradlew test` once; note baseline (pass/fail count).

### TEST session — exit criteria

| Rule | Detail |
|------|--------|
| Files | Only `src/test/**`, `src/test/resources/**`, `application-test.yml` if test-only profile |
| Compile | `./gradlew testClasses` **must pass** |
| Run | New/changed tests **expected red** until IMPL lands (`@Disabled("T0xx impl pending")` allowed with reason = impl task id) |
| Main | **No** new production endpoints or services for the story under test |
| Handoff | Mark **T0xx** `[x]` in `tasks.md`; leave session note (see template below) |

### IMPL session — exit criteria

| Rule | Detail |
|------|--------|
| Files | `src/main/**`, migrations, config, adapters per task |
| Tests | Named tests from paired TEST session **green** (enable `@Disabled` tests you own) |
| Scope | **Only** files required for listed T0xx; no drive-by refactors |
| Verify | Command in task row (e.g. `--tests '*booking*'`) **green** |
| Handoff | Mark **T0xx** `[x]`; if VERIFY row (T041, T049…), run full slice command |

### VERIFY / DOC / GATE / INFRA

- **VERIFY**: no new features; run aggregate test command; manual quickstart.
- **DOC**: `docs/**`, `README.md`, specs only.
- **GATE**: human checklist; no code.
- **INFRA**: Gradle, Compose, CI, Flyway schema without story logic.

### Handoff template (paste in PR or agent summary)

```text
Slice: S23 (no double-book)
Session: TEST | Tasks: T029
Track: TEST
Done: ConcurrentBookingIT (@Disabled until T035)
Verify: ./gradlew testClasses
Next: S23 IMPL → T035,T036
Blockers: needs S20 IMPL (happy book)
```

---

## Per-phase session plan (recommended order)

One **row** = one agent session (or parallel bundle where **[P]** and same track).

### Phase 0 gate

| Session | Track | Tasks | Flow / notes |
|---------|-------|-------|----------------|
| P0-GATE-A | GATE | T086 | api-booking + persistence + idempotency-scheduling-policy; blocks **T023** |
| P0-GATE-B | GATE | T115 | security-auth + deliverables; blocks **T056** |

### Phase 1 — shell

| Session | Track | Tasks | Depends |
|---------|-------|-------|---------|
| P1-INFRA-A | INFRA | T001–T004 | — |
| P1-INFRA-B | INFRA | T005–T008 [P] | T004 |

### Phase 2 — foundation

| Session | Track | Tasks | Depends |
|---------|-------|-------|---------|
| P2-INFRA-SCHEMA | INFRA | T009–T011 | P1 |
| P2-INFRA-JPA | INFRA | T012–T017 [P] | T009 |
| P2-IMPL-DOMAIN | IMPL | T018–T020 | T017 |
| P2-IMPL-WEB-SEC | IMPL | T021–T022 | T009 |
| P2-TEST-UNIT | TEST | T023–T024 [P] | T018–T020 |
| P2-TEST-IT | TEST | T025 | T009–T011 |

### Phase 3 — US1 book

| Session | Track | Tasks | User flow |
|---------|-------|-------|-----------|
| P3-US1-TEST-A | TEST | T026–T028, T113 [P] | F2 happy, validation, skill reject |
| P3-US1-TEST-B | TEST | T029–T031 [P] | concurrency, idempotency |
| P3-US1-TEST-C | TEST | T032, T077, T078 [P] | tie-break, adjacent, dealer/bay |
| P3-US1-IMPL-A | IMPL | T033–T036 | F2 core TX |
| P3-US1-IMPL-B | IMPL | T037–T040 | F2 idempotency, API, metrics |
| P3-US1-VERIFY | VERIFY | T041 | quickstart 2,4,5,7 |

**Rule**: Run **all P3-US1-TEST-*** before **P3-US1-IMPL-***, or keep failing ITs `@Disabled` until IMPL session id stated in annotation.

### Phase 4 — US2 availability

| Session | Track | Tasks | User flow |
|---------|-------|-------|-----------|
| P4-US2-TEST | TEST | T042–T045 [P] | F1, F2-15 |
| P4-US2-IMPL | IMPL | T046–T048 | F1 range/check |
| P4-US2-VERIFY | VERIFY | T049 | quickstart 1,3,6 |

### Phase 5 — US3 deliverables

| Session | Track | Tasks | Note |
|---------|-------|-------|------|
| P5-DOC-A | DOC | T050–T051, T054 [P] | README + cURL |
| P5-DOC-B | DOC | T052 | SDD; link T098 gateway doc |
| P5-IMPL-OPS | IMPL | T053, T055 | springdoc + actuator |
| P5-TEST-SC005 | TEST | T076 | **After** book API + T021; before gate B |
| P0-GATE-B | GATE | T115 | deliverables + security-auth — **blocks T056** |
| P5-VERIFY | VERIFY | T056 | full `./gradlew test` |
| P5-DOC-C | DOC | T057 | optional |

### Phase 6 — polish

| Session | Track | Tasks |
|---------|-------|-------|
| P6-MIXED | INFRA/DOC | T058–T061 — split: T058 IMPL, T059 VERIFY, T060 VERIFY, T061 IMPL |

### Phase 7–8 — US6 / US7

| Story | TEST session | IMPL session | VERIFY |
|-------|--------------|--------------|--------|
| US6 | T062–T063 | T064–T066, T067 if needed | T068 (F4) |
| US7 | T069–T070 | T071–T072, T073–T074 | T075 (F5) |

### Phase 9 — quality

| Session | Track | Tasks | Note |
|---------|-------|-------|------|
| P9-TEST | TEST | T079, T081 [P] | T076 lives in Phase 5 |
| P9-IMPL | IMPL | T080 | purge job after S24 |
| P9-INFRA | INFRA | T082–T084 [P] | Compose app + CI |
| P9-DOC | DOC | T085 | regen board |

### Phase 10 — discovery

| Session | Track | Tasks | Note |
|---------|-------|-------|------|
| P10-TEST-T111 | TEST | T111 | `DealershipGetIT` |
| P10-IMPL-T087 | IMPL | T087 | GET dealership — after T111 |
| P10-TEST-T088 | TEST | T088 | `DealershipServiceTypesIT` |
| P10-IMPL-T106 | IMPL | T106 | GET service-types — after T088 |
| P10-TEST-T089 | TEST | T089 | `AppointmentListIT` |
| P10-IMPL-T107 | IMPL | T107 | GET list — after T089 |

### Phase 11 — P4 hardening

| Session | Track | Tasks |
|---------|-------|-------|
| P11-TEST | TEST | T090–T093 [P] |
| P11-TEST-T094 | TEST | T094 | `CancelIdempotencyIT` |
| P11-IMPL-T108 | IMPL | T108 | cancel idempotency service — after T094 |

### Phase 12 — backlog

| Session | Track | Tasks |
|---------|-------|-------|
| P12-TEST-T095 | TEST | T095 | `OAuthScopeIT` |
| P12-IMPL-T109 | IMPL | T109 | scopes + PKCE — after T095 |
| P12-TEST-T096 | TEST | T096 | `AdminResourceIT` |
| P12-IMPL-T110 | IMPL | T110 | admin APIs — after T096 |
| P12-DOC | DOC | T098 | gateway doc (done) |

### Phase 13 — shop realism

| Session | Track | Tasks | User flow |
|---------|-------|-------|-----------|
| P13-INFRA | INFRA | T099 | FR-024 schema |
| P13-IMPL-DOMAIN | IMPL | T100 | `ShopHours` |
| P13-TEST-UNIT | TEST | T101 | `ShopHoursTest`, policy hours unit |
| P13-IMPL-POLICY | IMPL | T105, T102 | FR-024 then FR-025 |
| P13-TEST-IT | TEST | T103 | quickstart **11** |
| P13-DOC | DOC | T104 |

---

## Task track legend (in tasks.md)

| Tag | Session type |
|-----|----------------|
| `INFRA` | Tooling, schema, entities, CI, Compose |
| `IMPL` | Production logic, controllers, jobs |
| `TEST` | Unit + integration tests only |
| `VERIFY` | Run slice; no new behavior |
| `DOC` | README, SDD, specs |
| `GATE` | Human checklist |
| `MIXED` | Explicitly allowed both (rare) |

---

## Flow ↔ session map (Keyloop path)

```text
T086 → P1 → P2 → P3 TEST (T026–T032,T077,T078,T113) → P3 IMPL → T041
  → P4 → T049
  → P5 (T050–T055) → T076 → T115 → T056
  → optional P13 shop → optional P7–P8, P9–P12
```

Full numbered queue: [implementation-sequence.md](./implementation-sequence.md) §2.

### Parallel agents (safe)

| Can run together | Condition |
|------------------|-----------|
| T026 + T027 + T028 | Same TEST session bundle or 3 agents if only test files differ |
| T012–T016 | Different entity files |
| T076 + T077 + T078 | Different test classes |
| **Do not** parallel | Same file; T033 vs T035 without contract frozen |

---

## Single-task session prompt (copy for agent)

```text
You are IMPL|TEST agent for AppointmentScheduler Keyloop feature 001.

Task ids: T0xx only.
Read: specs/001-unified-service-scheduler/implementation-sessions.md (session rules).
Read: task description in tasks.md for T0xx.
Track: TEST|IMPL — do not edit the other tree except test fixtures.

Exit: handoff template filled; tasks.md T0xx checked if user asked commit.
```