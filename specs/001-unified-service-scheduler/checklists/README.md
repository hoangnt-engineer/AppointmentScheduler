# Checklists: 001 Unified Service Scheduler

**Purpose**: Requirements-quality gates for the full Keyloop Scenario A feature (not implementation tests).

**Feature**: [spec.md](../spec.md) · [plan.md](../plan.md)

## When to use

| Stage | Checklists to run |
|-------|-------------------|
| After specify/clarify | [requirements.md](./requirements.md) (maintained by `/speckit-specify`, `/speckit-clarify`) |
| Before `/speckit-tasks` or Phase 1 code | All custom checklists below |
| Before `/speckit-implement` | `requirements.md` + **all** custom checklists below MUST pass; unresolved items need explicit reviewer waiver |
| Before submission / PR to Keyloop | **T115**: [deliverables.md](./deliverables.md) + [security-auth.md](./security-auth.md); before **T056** |

## Custom checklists (reviewer-owned)

| File | Items | Domain |
|------|-------|--------|
| [api-booking.md](./api-booking.md) | CHK001–CHK039 | REST API, booking, availability, concurrency, cross-artifact consistency |
| [persistence.md](./persistence.md) | CHK001–CHK020 | data-model.md, Flyway, UUID, overlap indexes, seed |
| [security-auth.md](./security-auth.md) | CHK001–CHK018 | Optional JWT, customer resolution, actuator exposure |
| [deliverables.md](./deliverables.md) | CHK001–CHK023 | US3, SDD, README, tests, video, AI narrative, constitution |
| [idempotency-scheduling-policy.md](./idempotency-scheduling-policy.md) | CHK001–CHK029 | Optional booking idempotency, FR-010a / shared policy, cross-artifact gaps |
| [project-readiness.md](./project-readiness.md) | CHK001–CHK038 | **Whole-project** holism: milestones, P1/P4 gates, artifact roles, cross-doc consistency |

**Whole-project gate:** run [project-readiness.md](./project-readiness.md) after domain checklists when scope spans spec + plan + tasks + supporting docs.

## Milestones and slices

| Milestone | Tasks | Slices | Gate |
|-----------|-------|--------|------|
| MVP | `T041` | `S20`–`S28` | Keyloop core |
| Keyloop-ready | `T041`–`T056` | `S30`–`S43` | `T115` then `T056` |
| P4 product | `T062`–`T075` | `S60`–`S63`, `S70`–`S72` | non-gating |
| Shop realism | `T099`–`T103` | `S80`–`S83` | non-gating |

## Implementation tracking

| Artifact | Purpose |
|----------|---------|
| [tasks.md](../tasks.md) | **T001–T118** (TEST/IMPL split — [task-tracks.md](../task-tracks.md)) |
| [tasks-board.html](../tasks-board.html) | Browser UI: status per task, filters, export/import JSON |

**Marker semantics**: `[x]` = reviewer satisfied that *requirements are well-written*; not “built in code”.

## Lower priority (P4) — US6 cancel / US7 reschedule

In **spec, plan, openapi, data-model, and tasks** (T062–T075, hardening **T090–T094**). **Not gating** Keyloop Scenario A minimum; optional checklist pass after US1–US3 green. See [be-scope-and-priorities.md](../be-scope-and-priorities.md).

## Deferred feature (US4–US5)

Backlog tasks **T095–T098** (OAuth, admin CRUD, turnover buffer, gateway doc). Remain **out of baseline** checklists except deliverables/SDD boundary items. See [deliverables.md](./deliverables.md).

## Notes

- `/speckit-implement` may read checkbox state; agents do not mark items `[x]` without reviewer intent.
- Regenerate or append via `/speckit-checklist <domain>` when scope changes.