# Backend scope and task priorities (clarification)

**Minimal business units**: [business-slices.md](./business-slices.md) (**S00–S101**) — one slice ≈ one agent outcome; **TEST then IMPL** per slice.

**Canonical tasks**: [tasks.md](./tasks.md) — **117** tasks (**T001–T118**, **T097** unused, **T098** done). **Gates**: **T086**, **T115** (Phase 0).

---

## Scope at a glance (coarse)

| Area | Pri | Keyloop gate? | Slice tier |
|------|-----|---------------|------------|
| Platform + rules engine | P0 | yes | S00–S15 |
| Book (US1) | P1 | yes | S20–S28 |
| Availability (US2) | P1 | yes | S30–S34 |
| Deliverables (US3) | P1–P2 | yes | S40–S43 |
| Discovery | P3 | no | S50–S52 |
| Cancel / reschedule | P4 | no | S60–S72 |
| Shop hours + turnover | P2 | no | S80–S83 |
| Quality / P4 hardening | P2–P3 | no | S90–S98 |
| OAuth / admin backlog | P3–P5 | no | S100–S101 |

**Out of scope**: waitlists, payments, DMS, admin UI, frontend, shop-floor states beyond CONFIRMED/CANCELLED.

---

## Priority legend

| Pri | Meaning |
|-----|---------|
| **P0** | S00–S15 + gates **T086** / **T115** — blocks code / submission |
| **P1** | S20–S43 — Scenario A |
| **P2** | S80–S83, S90–S96, polish |
| **P3** | S50–S52, S100 |
| **P4** | S60–S72, S97–S98 |
| **P5** | S101 |

---

## Milestones (slice-based)

| Milestone | Slices complete | Verify task |
|-----------|-----------------|-------------|
| **Foundation** | S00–S15 | T025 |
| **MVP book** | S20–S28 | **T041** |
| **+ Availability** | S30–S34 | **T049** |
| **Keyloop-ready** | S40–S43 | **T115** → **T056** |
| **Shop impress** | S80–S83 | quickstart 11 |
| **Product P4** | S60–S72, S97–S98 | T068, T075 |

---

## Phase → slice map (tasks unchanged)

| tasks.md phase | Primary slices |
|----------------|----------------|
| **0** | S00 gate (**T086**); S43 gate (**T115**) |
| 1–2 | S00–S15 |
| 3 US1 | S20–S28 |
| 4 US2 | S30–S34 |
| 5 US3 | S40–S43 |
| 6 | polish (within S95) |
| 7–8 | S60–S72 |
| 9 | S90–S96 |
| 10 | S50–S52 |
| 11 | S97–S98 |
| 12 | S100–S101 |
| 13 | S80–S83 |

---

## Artifacts

| File | Role |
|------|------|
| [business-slices.md](./business-slices.md) | **Smallest scope units** |
| [user-flows-and-edge-cases.md](./user-flows-and-edge-cases.md) | Runtime flows F0–F9 |
| [implementation-sequence.md](./implementation-sequence.md) | **Numbered order + session tickets** |
| [sequence-board.html](./sequence-board.html) | **Next SEQ + agent prompt** (regen `_gen_sequence_board.ps1`) |
| [implementation-sessions.md](./implementation-sessions.md) | TEST/IMPL session rules |
| [openapi.yaml](./contracts/openapi.yaml) | Contract |

---

## SDLC review

Full task audit vs lifecycle + business scope: [tasks-sdlc-business-review.md](./tasks-sdlc-business-review.md).

## Next agent step

Pick **one slice** (e.g. **S23**). Run its **TEST** task(s), then **IMPL** task(s), then parent **VERIFY** if slice closes a story.