# Unified Service Scheduler — Keyloop Scenario A

Backend service for **resource-constrained** dealership appointments: every booking reserves a **qualified technician** and a **suitable service bay** for the **full job duration**, with real-time availability and transactional concurrency control.

**Role**: Senior Java backend submission (Spring Boot 3.5 · Java 21 · PostgreSQL · Flyway).

## Status

| Milestone | Scope | Artifact |
|-----------|--------|----------|
| **Design (current)** | Spec, plan, OpenAPI, tasks **T001–T118**, SDD + [Keyloop traceability](docs/keyloop-submission-positioning.md) | This repo |
| **Keyloop gate** | US1–US3 — book, availability, tests, README | [tasks.md](specs/001-unified-service-scheduler/tasks.md) through **T056** |
| **Senior signal** | Shop hours + turnover (FR-024/025) | Phase 13 **T099–T103** |
| **Product P4** | Cancel, reschedule | Tasks **T062–T075** |

Implementation: after gate **T086**, work **one [business slice](specs/001-unified-service-scheduler/business-slices.md) (Sxx) per agent** → [tasks.md](specs/001-unified-service-scheduler/tasks.md) TEST then IMPL — [task-tracks.md](specs/001-unified-service-scheduler/task-tracks.md).

## Quick links

| Document | Purpose |
|----------|---------|
| [System Design (SDD)](docs/system-design.md) | Keyloop Part 1 — architecture, concurrency, domain |
| [Submission positioning](docs/keyloop-submission-positioning.md) | What reviewers should notice |
| [User flows & edge cases](specs/001-unified-service-scheduler/user-flows-and-edge-cases.md) | Full journey catalog |
| [OpenAPI](specs/001-unified-service-scheduler/contracts/openapi.yaml) | REST contract |
| [Quickstart scenarios](specs/001-unified-service-scheduler/quickstart.md) | Manual acceptance (1–11) |
| [Production hardening](docs/production-hardening.md) | Assessment vs production auth |

## Build & run *(after implementation)*

```bash
docker compose up -d
./gradlew bootRun
./gradlew test
```

Demo UUIDs: README table *(T050)* aligned with Flyway `V2__demo_seed.sql`.

## Differentiators (why this is not “CRUD + calendar”)

- **`SchedulingPolicy`** — one rule engine for **GET availability** and **POST book** (eliminates drift).
- **Pessimistic locks + overlap query** in one transaction — documented trade-off vs DB exclusion constraints.
- **Half-open intervals** `[start, end)` with explicit adjacent vs overlap tests.
- **Shop realism**: opening hours (local timezone) + **15m turnover** (configurable to `0` for Keyloop-style adjacent demos).
- **Integrator hygiene**: RFC 7807 stable codes, optional `Idempotency-Key`, CI OpenAPI check.

## AI Collaboration Narrative

*(Implement T051 — summarize how Spec Kit + Cursor shaped spec, plan, tasks, tests-first booking and concurrency ITs.)*

## License / author

Keyloop technical assessment — private submission repository.