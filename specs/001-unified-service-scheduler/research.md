# Research: Unified Service Scheduler (001)

**Date**: 2026-11-28  
**Status**: Complete — no NEEDS CLARIFICATION remain

## Concurrency without exclusion constraints

- **Decision**: Pessimistic `SELECT … FOR UPDATE` on technician and service bay rows (ascending id) plus overlap query on `appointment` before insert in one transaction; lock timeout ~5s.
- **Rationale**: Matches spec FR-009/009a/009b and grill confirmation; sufficient for assessment concurrency tests when backed by integration tests (SC-006).
- **Alternatives**: PostgreSQL `tstzrange` exclusion constraints (stronger, rejected for scope); optimistic `@Version` on resources only (insufficient without appointment overlap query).

## Half-open interval overlap

- **Decision**: Store `start_at` / `end_at` as `timestamptz`; overlap predicate: `start < other_end AND end > other_start` for `[start, end)`.
- **Rationale**: Spec clarifications; adjacent slots allowed.
- **Alternatives**: Closed intervals (rejected); GiST exclusion (deferred).

## Optional JWT on shared routes

- **Decision**: Spring Security OAuth2 Resource Server with `permitAll` on booking/availability; validate Bearer when present; invalid → 401; `customer_id` JWT claim mapped to customer.
- **Rationale**: FR-011a, anonymous README path, video JWT demo.
- **Alternatives**: Separate authenticated routes (rejected); auth required everywhere (rejected).

## Availability API shape

- **Decision**: Two operations — range slot list (max 31 days, step = service duration) and single-slot check; slots include proposed pair ids.
- **Rationale**: Spec Decisions Resolved; Keyloop real-time check.
- **Alternatives**: Book-only (rejected).

## Auto-assign tie-break

- **Decision**: Lowest `technician_id`, then lowest `service_bay_id` among eligible free pairs.
- **Rationale**: Deterministic tests and demos (grill Q4).

## Error model

- **Decision**: RFC 7807 `application/problem+json`; codes e.g. `VALIDATION_ERROR`, `RESOURCE_UNAVAILABLE`, `BOOKING_CONFLICT`, `RANGE_TOO_WIDE`.
- **Rationale**: FR-011, Spring 6 native support.

## Reference stack

- **Decision**: Java 21, Spring Boot 3.5.x, Gradle Kotlin DSL, PostgreSQL 16, Flyway, Testcontainers, Keycloak 26.x in Compose, springdoc-openapi.
- **Rationale**: Constitution implementation defaults + grill reference implementation.
- **Alternatives**: Other stacks (out of scope for this repo plan).

## Observability

- **Decision**: Actuator health/readiness; structured JSON logs; Micrometer counter `booking.conflicts`.
- **Rationale**: Accepted P-1, NFR-002.

## SDD location

- **Decision**: `docs/system-design.md` (Keyloop Part 1).
- **Rationale**: Accepted P-4.