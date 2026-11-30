# Persistence Requirements Quality Checklist

**Purpose**: Validate that database, entity, migration, and integrity requirements are complete and consistent with booking/concurrency needs.

**Created**: 2026-11-29

**Feature**: [data-model.md](../data-model.md) · [spec.md](../spec.md) · [plan.md](../plan.md)

**Review Ownership**: Reviewer-owned requirements-quality artifact; `[x]` ≠ implementation complete.

## Requirement Completeness

- [x] CHK001 - Are all Key Entities from spec represented as tables with documented PK/FK? [Completeness, Spec Key Entities, data-model.md]
- [x] CHK002 - Are junction tables for skills and bay–service-type support documented with composite keys? [Completeness, data-model.md]
- [x] CHK003 - Are appointment interval columns and status baseline values specified for persistence? [Completeness, data-model.md appointment]
- [x] CHK004 - Is overlap detection storage requirement (CONFIRMED rows only) explicit in data model? [Completeness, data-model.md partial indexes]
- [x] CHK005 - Are Flyway migration boundaries (schema vs seed) defined as requirements? [Completeness, data-model.md Flyway layout, plan Phase 1]
- [x] CHK006 - Is demo seed minimum from spec Dependencies reflected in data-model seed section? [Completeness, Spec Dependencies]

## Requirement Clarity

- [x] CHK007 - Is UUID identifier strategy documented for API, JWT, and PostgreSQL consistently? [Clarity, data-model.md § Conventions]
- [x] CHK008 - Is half-open interval stored as `start_at` / `end_at` with `end > start` CHECK clarified? [Clarity, data-model.md]
- [x] CHK009 - Is auto-assign tie-break defined for UUID sort order where spec says “lowest technicianId”? [Clarity, data-model.md § Design principles, Ambiguity]
- [x] CHK010 - Are pessimistic lock targets (technician, service_bay rows) identified in persistence design? [Clarity, data-model.md § Pessimistic locking]
- [x] CHK011 - Is denormalized `appointment.dealership_id` consistency rule documented? [Clarity, data-model.md]

## Requirement Consistency

- [x] CHK012 - Do openapi `format: uuid` fields align with data-model FK types? [Consistency, contracts/openapi.yaml, data-model.md]
- [x] CHK013 - Does overlap SQL in data-model match spec FR-007–009a predicate? [Consistency, data-model.md vs Spec]
- [x] CHK014 - Are FR-009a “no exclusion constraint” and plan concurrency approach consistent with schema (no tstzrange)? [Consistency, plan.md, research.md]
- [x] CHK015 - Does partial index strategy match “CONFIRMED only” overlap queries in plan? [Consistency, data-model.md, plan booking TX]

## Acceptance Criteria Quality

- [x] CHK016 - Can SC-001 be traced to appointment column requirements (customer, vehicle, tech, bay)? [Measurability, Spec SC-001]
- [x] CHK017 - Does data-model support proving SC-002/SC-006 without mandating a specific test tool? [Measurability, Spec SC-006]

## Scenario Coverage

- [x] CHK018 - Are skill-gated service type requirements expressible in seed/reference tables? [Coverage, Spec Dependencies, data-model Demo seed]
- [x] CHK019 - Are concurrent booking persistence requirements (single TX, no partial row) stated outside code comments? [Coverage, Spec FR-009, plan.md]

## Edge Case Coverage

- [x] CHK020 - Are adjacent-slot non-overlap requirements consistent between domain rules and DB overlap query? [Edge Case, Spec FR-007, data-model.md]

## Notes

- DB-owned CHECK/UNIQUE/FK requirements should stay in data-model; app-only rules should be listed under Application invariants
- Regenerate items if schema design changes materially