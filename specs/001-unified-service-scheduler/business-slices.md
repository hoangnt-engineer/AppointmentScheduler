# Business slices — minimal scope units

**Purpose**: Smallest **business-testable** units for multi-agent work. Each slice = one outcome, usually **one TEST task** + **one IMPL task** (or INFRA-only). Ordered by **dependency**, not task id.

**Maps**: Flow [user-flows-and-edge-cases.md](./user-flows-and-edge-cases.md) · Tasks [tasks.md](./tasks.md) · Tracks [task-tracks.md](./task-tracks.md) · **Order**: [implementation-sequence.md](./implementation-sequence.md)

**Gate**: Mark **Keyloop** = mandatory for Scenario A submission.

---

## How to run a slice

```text
1. Complete dependency slices (check Dependencies column).
2. TEST session → slice TEST task(s); red OK or @Disabled(impl Txxx).
3. IMPL session → slice IMPL task(s).
4. Slice VERIFY → listed command or parent VERIFY task (T041, T049, …).
```

---

## Tier 0 — Platform (no business API)

| Slice | Business outcome | Flow | TEST | IMPL / INFRA | Deps | Keyloop |
|-------|------------------|------|------|--------------|------|---------|
| **S00** | Repo builds | — | — | T001–T004 | — | yes |
| **S01** | Local Postgres + IT harness | F6 | — | T005–T008 | S00 | yes |
| **S02** | DB schema + demo seed load | — | T025 | T009–T011 | S00 | yes |
| **S03** | JPA model matches data-model | — | — | T012–T017 | S02 | yes |

---

## Tier 1 — Scheduling rules engine (shared US1 + US2)

| Slice | Business outcome | Flow | TEST | IMPL / INFRA | Deps | Keyloop |
|-------|------------------|------|------|--------------|------|---------|
| **S10** | Half-open overlap math correct | A1 | T023 | T018 | S02 | yes |
| **S10b** | Dual-resource value types (`ServiceInterval`, `TechnicianBayPair`) | Keyloop #1–2 | — | T117 | S10 | yes |
| **S11** | Skill eligibility (all skills required) | B1, SK-01–02 | T112, T024 | T019 | S03 | yes |
| **S11b** | Bay supports service type | B2 | T024 | T019 | S03 | yes |
| **S12** | Single `SchedulingPolicy` for read checks | FR-010a | T024 | T020 | S10,S10b,S11 | yes |
| **S13** | Stable RFC 7807 errors | G1 | — | T021 | S00 | yes |
| **S14** | Anonymous + optional JWT shell | E1–E2 | — | T022 | S00 | yes |
| **S15** | Flyway smoke on clean DB | F6 | T025 | — | S02 | yes |

---

## Tier 2 — Book appointment (US1)

| Slice | Business outcome | Flow / spec | TEST | IMPL | Deps | Keyloop |
|-------|------------------|-------------|------|------|------|---------|
| **S20** | Valid book → 201 with 4 links | F2-A, US1#1 | T026 | T033–T039,T038 | S12,S13,S14 | yes |
| **S21** | Reject skill-gated book w/o qualified tech | F2-4, US1#8, SK-03 | T113 | T035 | S20,S11 | yes |
| **S21b** | Reject bad refs / one-id-only / no pair | F2-1–3,6–7 | T027 | T035 | S20 | yes |
| **S21c** | Wrong dealership / bay not supported | F2-2,5, SK-07 | T078 | T035 | S20 | **yes** (run before **T041**) |
| **S22** | Customer from vehicle / JWT / body | F2-8–11, US1#10–12 | T028 | T033 | S20 | yes |
| **S23** | No double-book same slot | F2-16, SC-006 | T029 | T035,T036 | S20 | yes |
| **S24** | Idempotent POST replay | F2-20–21, H1 | T030,T031 | T037 | S20 | yes |
| **S25** | Auto-assign lowest UUID pair | F2-26, US1#5 | T032 | T034 | S20 | yes |
| **S26** | Explicit pair only when requested | F2-B, US1#6 | T027 | T034 | S20 | yes |
| **S27** | Booking conflicts metered | G2 | — | T040 | S23 | yes |
| **S28** | US1 slice closed | F2 | — | VERIFY **T041** | S20–S27 | yes |

---

## Tier 3 — Availability (US2)

| Slice | Business outcome | Flow | TEST | IMPL | Deps | Keyloop |
|-------|------------------|------|------|------|------|---------|
| **S30** | Range lists only bookable full slots | F1-1–4, SK-05–06 | T042, T114 | T046,T047,T048 | S12 | yes |
| **S31** | Single start check true/false | F1b | T043 | T047,T048 | S12 | yes |
| **S32** | Range > 31 days rejected | F1-5 | T044 | T047 | S30 | yes |
| **S33** | Check true then book loses race → 409 | F2-15 | T045 | T035 | S20,S31 | yes |
| **S34** | US2 slice closed | F1 | — | VERIFY **T049** | S30–S33 | yes |

---

## Tier 4 — Submission (US3)

| Slice | Business outcome | Flow | TEST/VERIFY | IMPL/DOC | Deps | Keyloop |
|-------|------------------|------|-------------|----------|------|---------|
| **S40** | Reviewer runs full test suite | F6 | T056 | T053,T055 | S28,S34 | yes |
| **S41** | README + SDD + AI story | F6 | — | T050–T052,T051 | S28 | yes |
| **S42** | cURL / OpenAPI match contract | F6 | T059 | T053,T054 | S34 | yes |
| **S43** | Keyloop-ready bundle | F6 | T056 | T057 opt | S40–S42 | yes |

---

## Tier 5 — Discovery (integrator browse)

| Slice | Business outcome | Flow | TEST | IMPL | Deps | Keyloop |
|-------|------------------|------|------|------|------|---------|
| **S50** | GET dealership profile | F0 | T111 | T087 | S28 | no |
| **S51** | GET service types for dealer | F0 | T088 | T106 | S28 | no |
| **S52** | List own appointments | F3-4 | T089 | T107 | S28 | no |

---

## Tier 6 — Cancel (US6, P4)

| Slice | Business outcome | Flow | TEST | IMPL | Deps | Keyloop |
|-------|------------------|------|------|------|------|---------|
| **S60** | Cancel frees slot | F4-1,F4-5 | T062 | T064–T066 | S28 | no |
| **S61** | Cancel rules 404/403/200 idempotent | F4-2–4 | T063 | T064 | S60 | no |
| **S62** | GET appointment ownership | F3 | — | T065 | S60 | no |
| **S63** | Cancel slice closed | F4 | — | VERIFY **T068** | S60–S62 | no |

---

## Tier 7 — Reschedule (US7, P4)

| Slice | Business outcome | Flow | TEST | IMPL | Deps | Keyloop |
|-------|------------------|------|------|------|------|---------|
| **S70** | Reschedule happy path | F5-1 | T069 | T071,T072 | S28 | no |
| **S71** | Reschedule conflict unchanged row | F5-2 | T070 | T071 | S70 | no |
| **S72** | Reschedule slice closed | F5 | — | VERIFY **T075** | S70–S71 | no |

---

## Tier 8 — Shop calendar (senior signal)

| Slice | Business outcome | Flow | TEST | IMPL / INFRA | Deps | Keyloop |
|-------|------------------|------|------|--------------|------|---------|
| **S80** | Opening hours in DB | F1-11 | — | T099 | S02 | no |
| **S81** | Local shop window math | FR-024 | T101 | T100,T105 | S80,S12 | no |
| **S82** | Turnover blocks next slot | F1-10, FR-025 | T103 | T102 | S81 | no |
| **S83** | Hours + turnover E2E | quickstart 11 | T103 | — | S81,S82 | no |

---

## Tier 9 — Quality & hardening

| Slice | Business outcome | Flow / SC | TEST | IMPL | Deps | Keyloop |
|-------|------------------|-----------|------|------|------|---------|
| **S90** | All stable Problem codes | SC-005 | T076 | T021 | S13 | no |
| **S91** | Adjacent appointments allowed | A2 | T077 | T036 | S28 | no |
| **S92** | Skill/bay/dealer validation regression | B1,B2 | T112–T114, T077, T078 | T019,T020 | S28,S34 | yes (Keyloop) |
| **S93** | Lock timeout behavior | F2-19 | T079 | T004,T036 | S23 | no |
| **S94** | Idempotency row purge | H3 | — | T080 | S24 | no |
| **S95** | Observability smoke | NFR | T081 | T040,T058 | S27 | no |
| **S96** | CI + OpenAPI gate | F6 | T084 | T083 | S43 | no |
| **S97** | Cancel policy + concurrency | F4-7 | T090,T093 | T108 | S63 | no |
| **S98** | Reschedule concurrency | F5-6 | T091,T092 | T071 | S72 | no |

---

## Tier 10 — Backlog (optional)

| Slice | Outcome | TEST | IMPL |
|-------|---------|------|------|
| **S100** | OAuth scopes | T095 | T109 |
| **S101** | Admin CRUD | T096 | T110 |

---

## Recommended agent order (minimal path to Keyloop)

```text
GATE T086
→ S00–S15 (foundation)
→ S20 → S21 → S22 → S23 → S24 → S25 → S28 (T041)
→ S30 → S31 → S32 → S33 → S34 (T049)
→ S40–S43 (T056)
→ optional S80–S83, S50–S52, S60–S72 for impress
```

Each **bold Sxx** can be **one agent session** if you only run that slice's TEST then IMPL tasks.

---

## Slice → quickstart

| Quickstart | Slices |
|------------|--------|
| 1 | S30, S31, S20 |
| 2 | S21 |
| 3 | S33 |
| 4 | S23 |
| 5 | S22, S14 |
| 6 | S32 |
| 7 | S24 |
| 8 | S60, S62 |
| 9 | S70, S71 |
| 10 | S50, S51 |
| 11 | S83 |

---

## Maintenance

When adding a flow edge case, add a **new slice row** (do not enlarge an existing slice). Link new **TEST** + **IMPL** tasks in [tasks.md](./tasks.md).