# Checklists: 001 Unified Service Scheduler

**Purpose**: Requirements-quality gates for the full Keyloop Scenario A feature (not implementation tests).

**Feature**: [spec.md](../spec.md) · [plan.md](../plan.md)

## When to use

| Stage | Checklists to run |
|-------|-------------------|
| After specify/clarify | [requirements.md](./requirements.md) (maintained by `/speckit-specify`, `/speckit-clarify`) |
| Before `/speckit-tasks` or Phase 1 code | All custom checklists below |
| Before submission / PR to Keyloop | [deliverables.md](./deliverables.md) + spot-check [api-booking.md](./api-booking.md) |

## Custom checklists (reviewer-owned)

| File | Items | Domain |
|------|-------|--------|
| [api-booking.md](./api-booking.md) | CHK001–CHK038 | REST API, booking, availability, concurrency, cross-artifact consistency |
| [persistence.md](./persistence.md) | CHK001–CHK020 | data-model.md, Flyway, UUID, overlap indexes, seed |
| [security-auth.md](./security-auth.md) | CHK001–CHK018 | Optional JWT, customer resolution, actuator exposure |
| [deliverables.md](./deliverables.md) | CHK001–CHK022 | US3, SDD, README, tests, video, AI narrative, constitution |

## Implementation tracking

| Artifact | Purpose |
|----------|---------|
| [tasks.md](../tasks.md) | Canonical T001–T065 list |
| [tasks-board.html](../tasks-board.html) | Browser UI: status per task, filters, export/import JSON |

**Marker semantics**: `[x]` = reviewer satisfied that *requirements are well-written*; not “built in code”.

## Deferred feature (US4–US5)

Nice-to-have stories in spec are **out of baseline** checklists except where deliverables or SDD must document intentional exclusion. See [deliverables.md](./deliverables.md) boundary items.

## Notes

- `/speckit-implement` may read checkbox state; agents do not mark items `[x]` without reviewer intent.
- Regenerate or append via `/speckit-checklist <domain>` when scope changes.