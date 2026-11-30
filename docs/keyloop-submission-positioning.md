# Keyloop submission — senior backend engineer positioning

**Audience**: Keyloop technical reviewers · **Scenario**: A (Unified Service Scheduler) · **Role signal**: Senior Java / Spring / PostgreSQL backend.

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
| **Security honesty** | Anonymous for demo; `production-hardening.md` | Knows assessment vs production boundary |
| **Observability** | `booking.conflicts`, structured logs, health | NFR-002 without over-building |

## Mapping to Keyloop Scenario A

| Requirement | Artifact |
|-------------|----------|
| Resource constrained booking | US1, `BookAppointmentService`, FR-001–009 |
| Real-time availability | US2, two GETs, FR-010 |
| Confirmed appointment record | `appointment` table, FR-006 |
| REST + persistence | OpenAPI + Flyway |
| Tests | Unit + `ConcurrentBookingIT` |
| SDD | `docs/system-design.md` |
| README + AI narrative | T050–T051 |

P4 cancel/reschedule and discovery APIs show **product thinking** without blocking the Scenario A gate.

## Suggested 5–10 min video storyboard

1. Problem: double-book tech or bay (30s).
2. Architecture diagram: layers + `SchedulingPolicy` (1 min).
3. Demo: GET availability → POST book → show DB row (2 min).
4. Demo or test output: parallel POST → one 409 (1 min).
5. Mention shop hours / turnover / idempotency (1 min).
6. AI collaboration: Spec Kit + tasks + tests first (30s).
7. Learnings: pessimistic locks vs exclusion; re-validate at book (1 min).

## If time is short before submission

**Must**: Phases 1–5 (through T056). **Strongly recommended**: T076–T084 (CI + Problem Details), T099–T103 (shop realism). **Nice**: P4 cancel/reschedule (differentiates vs minimal submissions).