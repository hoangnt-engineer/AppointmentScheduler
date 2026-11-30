# Skill & eligibility — TEST task traceability

**Rule (FR-003)**: Technician must hold **every** skill required by the service type. **Seed**: service type **diesel** (or equivalent) requires a skill not held by all technicians — see [data-model.md](./data-model.md) Demo seed.

**Related**: bay support (US1 #9) — paired with skill in slice **S11** / **S21**.

---

## Requirement → TEST matrix

| ID | Requirement | Must prove | TEST task(s) | Layer |
|----|-------------|------------|--------------|-------|
| **SK-01** | Technician holds **all** required skills | `true` / `false` in domain | **T112** `EligibilityRulesTest` | unit |
| **SK-02** | `SchedulingPolicy` uses skill rules | eligible pair query | **T024** `SchedulingPolicyTest` (skill scenarios) | unit |
| **SK-03** | Book skill-gated type — no qualified tech | US1 #8, F2-4 | **T113** `BookingSkillRejectionIT` | IT |
| **SK-04** | Book skill-gated type — qualified tech | happy diesel book | **T026** uses `DemoIds` skill-gated type **or** **T113** companion happy case | IT |
| **SK-05** | Availability hides slots without qualified tech | US2 #2, F1-1 | **T114** `AvailabilitySkillGatedIT` | IT |
| **SK-06** | Range/check same rules as book | FR-010a | **T042**, **T043** (include skill-gated `serviceTypeId`) | IT |
| **SK-07** | Wrong dealership / bay support | US1 #4, #9 | **T027**, **T078** (bay + dealership) | IT |
| **SK-08** | Seed has skill-gated service type + 2 techs | Dependencies | **T025** `FlywayMigrationIT` + **T011** `DemoIds` | IT / const |
| **SK-09** | Reschedule re-validates skills | FR-019 | **T069**, **T070** (use skill-gated type where applicable) | IT |
| **SK-10** | Auto-assign picks **eligible** pair only | US1 #5 | **T032**, **T026** | unit / IT |

---

## All TEST tasks — skill relevance

| Task | Skill-related? | Action |
|------|----------------|--------|
| T023 | No | overlap only |
| T024 | **Yes** | scenarios SK-02 in class |
| T025 | **Yes** | assert seed: `service_type_skill`, 2 techs, 1 rare skill |
| T026 | **Yes** | at least one case with skill-gated `serviceTypeId` |
| T027 | Partial | one-id-only; skill → **T113** |
| T028 | No | customer |
| T029 | No | concurrency (use eligible pair) |
| T117 | No | domain `ServiceInterval`, `TechnicianBayPair` |
| T118 | No | no partial row on failed book |
| T029 | No | **SC-002**, SC-006; uses **T118** |
| T030–T031 | No | idempotency (FR-010c) |
| T116 | No | JWT 401 (FR-011a, US1 #13) |
| T032 | **Yes** | pairs must be skill-eligible |
| T042–T045 | **Yes** | **T114** + skill-gated filters in T042/T043 |
| T062–T063 | No | cancel |
| T069–T070 | Partial | reschedule skill-gated interval |
| T076 | Partial | stable code for validation if skill fail |
| T077 | No | adjacent |
| T078 | **Yes** | **bay + dealership only** (skill → T113) |
| T079 | No | lock |
| T081 | No | observability |
| T088 | No | catalog list |
| T089 | No | list appts |
| T090–T094 | No | cancel/reschedule policies |
| T095–T096 | No | backlog |
| T101 | No | shop hours unit |
| T103 | No | hours/turnover IT |
| T111 | No | dealership GET |
| **T112** | **Yes** | **SK-01** dedicated |
| **T113** | **Yes** | **SK-03, SK-04** dedicated |
| **T114** | **Yes** | **SK-05** dedicated |

---

## Slices (business-slices.md)

| Slice | Skill focus |
|-------|-------------|
| **S11** | T112 + T024 (skills); T019 IMPL |
| **S21** | T113 + T027 + T078 (bay/dealer) |
| **S30** | T114 + T042/T043 |
| **S92** | Regression bundle: T112–T114 + T078 |

---

## Acceptance checklist (implementer)

- [ ] `DemoIds` documents diesel/skill-gated `serviceTypeId` + qualified vs unqualified `technicianId`
- [ ] T112 green before T113 IMPL booking paths
- [ ] T113 before Keyloop demo (proves US1 #8)
- [ ] T114 before T049 (proves US2 with skill gate)
- [ ] No skill logic duplicated outside `EligibilityRules` + `SchedulingPolicy`

---

## Gaps closed (this review)

| Was | Fix |
|-----|-----|
| Skill only in **T078** (wrong scope) | **T113** in Phase 3; **T078** dealer/bay only |
| No availability skill IT | **T114** |
| Skill only implied in **T024** | **T112** + explicit T024 scenarios in task text |
| Seed skill-gated not asserted | **T025** scope extended in tasks.md |