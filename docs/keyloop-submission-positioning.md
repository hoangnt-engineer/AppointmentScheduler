# Keyloop submission — senior backend engineer positioning

**Audience**: Keyloop technical reviewers · **Scenario**: A (Unified Service Scheduler) · **Role signal**: Senior Java / Spring / PostgreSQL backend.

**Start here**: [docs/submission/final-submission.html](./submission/final-submission.html) — compliance hub, 15-min gate, form notes. Index: [docs/submission/index.html](./submission/index.html).

## What reviewers should see first

1. **Clone → `./gradlew test` → green** (Testcontainers, no manual DB).
2. **OpenAPI** matches running app (CI contract step T084).
3. **`docs/system-design.md`** — concurrency story, not generic CRUD.
4. **Video**: live Compose → availability → book → concurrent **409**.

## Differentiators (intentional design choices)

| Topic | What we did | Why it reads senior |
|-------|-------------|---------------------|
| **Dual-resource invariant** | Tech **and** bay for full duration | Models real workshop constraint, not calendar-only booking |
| **Rule unification** | `SchedulingPolicy` for check + book | Prevents availability/book drift (common production bug) |
| **Concurrency** | Pessimistic lock order + overlap in TX | Explicit trade-off vs exclusion constraints — documented |
| **Half-open time** | `[start, end)` + tests for adjacent vs overlap | Correct temporal logic |
| **Shop floor** | Opening hours + turnover buffer (FR-024/025) | Shows domain beyond CRUD; still testable |
| **Integrator safety** | Idempotency-Key, Problem Details stable codes | Production API hygiene |
| **Security honesty** | Guest book (FR-011a); JWT for list/cancel/reschedule; `production-hardening.md` | Assessment minimum vs owner-scoped lifecycle |
| **Observability** | `booking.conflicts`, structured logs, health | NFR-002 without over-building |

## Mapping to Keyloop Scenario A

| Keyloop core # | What reviewers check | Artifact | Demo / test |
|----------------|----------------------|----------|-------------|
| **1** Resource constrained booking | Vehicle, type, dealer, time; **both** tech + bay | US1, `BookAppointmentService`, FR-001–009, FR-010c | quickstart 1–2; `BookingHappyPathIT` |
| **2** Real-time availability | Full duration; **same rules** as book | US2, `FindAvailabilityService` + **`SchedulingPolicy`**, FR-010/010a | quickstart 3; stale book **409** |
| **3** Confirmed record | Customer, vehicle, technician, bay | `appointment`, FR-006, **SC-001** | IT + optional DB peek in video |
| Part 2 delivery | REST, DB, tests, SDD | OpenAPI, Flyway, **T056**, `docs/system-design.md` | README, AI narrative T051 |

**Do not** require shop hours (FR-024/025) or P4 cancel to pass the three core bullets — see SDD §8.

P4 cancel/reschedule and discovery APIs show **product thinking** without blocking the Scenario A gate.

## Suggested 5–10 min video storyboard

Aligned with [video-outline.html](./submission/video-outline.html):

1. Intro + Scenario A (45s).
2. SDD / hexagonal layers + `SchedulingPolicy` (90s).
3. **Gate demo** — guest cURL: availability → book → 409 (no Keycloak) (2 min).
4. **Optional** — PKCE + JWT list/cancel, labeled senior extension (45s).
5. `gradlew test` + concurrency ITs (45s).
6. AI collaboration — direct, verify, own (1–2 min).
7. Learnings + honest scope (BFF, gateway 429, admin stubs) (1 min).

## If time is short before submission

**Must**: Phases 1–5 (through T056). **Strongly recommended**: T076–T084 (CI + Problem Details), T099–T103 (shop realism). **Nice**: P4 cancel/reschedule (differentiates vs minimal submissions).