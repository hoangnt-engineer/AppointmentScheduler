# Research: Unified Service Scheduler (001)

**Date**: 2026-11-28 (grill supplements 2026-11-29)  
**Status**: Complete — no NEEDS CLARIFICATION remain

**Role**: decision record and rationale. Not normative for API behavior; `spec.md` and `contracts/openapi.yaml` are normative.

See [plan.md](./plan.md) § **Implementation defaults (grill 2026-11-29)** for the full list.

## Concurrency without exclusion constraints

- **Decision**: Pessimistic `SELECT … FOR UPDATE` on technician and service bay rows (ascending id) plus overlap query on `appointment` before insert in one transaction; lock timeout ~5s.
- **Rationale**: Matches spec FR-009/009a/009b and grill confirmation; sufficient for assessment concurrency tests when backed by integration tests (SC-006).
- **Alternatives**: PostgreSQL `tstzrange` exclusion constraints (stronger, rejected for scope); optimistic `@Version` on resources only (insufficient without appointment overlap query).

## Half-open interval overlap

- **Decision**: Store `start_at` / `end_at` as `timestamptz`; overlap predicate: `start < other_end AND end > other_start` for `[start, end)`.
- **Rationale**: Spec clarifications; adjacent slots allowed.
- **Alternatives**: Closed intervals (rejected); GiST exclusion (deferred).
- **Cancel/reschedule (US6/US7, P4)**: Status `CANCELLED` excluded from overlap SQL; reschedule reuses booking TX pattern with self excluded from overlap query — see spec FR-018–019.

## Optional JWT on shared routes

- **Decision**: Spring Security OAuth2 Resource Server with `permitAll` on booking/availability; validate Bearer when present; invalid → 401; `customer_id` JWT claim = customer UUID.
- **Rationale**: FR-011a, anonymous README path, video JWT demo.
- **Alternatives**: Separate authenticated routes (rejected); auth required everywhere (rejected).

## Availability API shape

- **Decision**: Two operations — range slot list (max 31 days, step = service duration) and single-slot check; slots include proposed pair ids.
- **Rationale**: Spec Decisions Resolved; Keyloop real-time check.
- **Alternatives**: Book-only (rejected).

## Availability range grid (grill 2026-11-29)

- **Decision**: Grid anchored at UTC midnight on the UTC date of `from`; step = `durationMinutes`; first emitted slot is smallest grid instant **≥ `from`**.
- **Rationale**: Deterministic demos/tests; misaligned `from` allowed without returning times before `from`.
- **Alternatives**: Reject misaligned `from` with 400; global epoch grid (rejected for readability).

## Range response volume (grill 2026-11-29)

- **Decision**: No API cap on slot count; README/video/quickstart use short ranges; SDD documents worst-case payload for 31-day window.
- **Rationale**: YAGNI for assessment; avoid surprise huge JSON in docs only.
- **Alternatives**: Hard cap with error code (deferred).

## BOOKING_CONFLICT payload (grill 2026-11-29)

- **Decision**: Generic RFC 7807 body (`BOOKING_CONFLICT`); no leaking conflicting appointment id or resource hint beyond human-readable `detail`.
- **Rationale**: Privacy and stable contract.
- **Alternatives**: Structured conflict metadata (deferred).

## Seed & test data (grill 2026-11-29)

- **Decision**: Frozen Flyway seed with fixed demo **UUID**s; README **Demo UUIDs** table; tests use shared constants.
- **Rationale**: Video, cURL, and IT alignment.
- **Alternatives**: Per-test SQL fixtures only (heavier).

## Shop opening hours (FR-024, 2026-11-29 product)

- **Decision**: Table `dealership_opening_hours`; evaluate booking/availability in `dealership.timezone` via `ShopHours` domain type.
- **Rationale**: Reviewers expect workshop realism without DMS; testable with seed Mon–Fri window.
- **Alternatives**: UTC-only shop (rejected for senior signal); hard-coded 9–5 in code (rejected).

## Turnover buffer (FR-025, 2026-11-29 product)

- **Decision**: Extend effective busy interval to `[start, end + turnover)` with default **15** minutes; overlap SQL uses extended end for conflict probes.
- **Rationale**: Matches shop handover practice; `turnover-minutes=0` preserves original adjacent-slot Keyloop tests.
- **Alternatives**: Buffer only in grid not book (rejected — would allow unrealistic books).

## JWT in automated tests (grill 2026-11-29)

- **Decision**: Default test suite uses `mockJwt()` with `customer_id`; Keycloak only on Compose/manual/video path.
- **Rationale**: Stable CI without Keycloak flake.
- **Alternatives**: Testcontainers Keycloak (rejected for cost).

## Actuator exposure (grill 2026-11-29)

- **Decision**: Public unauthenticated **health** and **readiness** only; other actuator endpoints secured/disabled by default.
- **Rationale**: P-1 without exposing env/metrics.
- **Alternatives**: Full actuator public (rejected).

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

## Public identifiers (grill 2026-11-29)

- **Decision**: **UUID** primary keys exposed in REST JSON (`format: uuid`); tie-break uses PostgreSQL `ORDER BY id ASC`.
- **Rationale**: Dealer schedulers (e.g. myKaarma appointment/customer/dealer UUIDs) and API guidance favor opaque string IDs over enumerable integers.
- **Alternatives considered**: UUIDv7-only generation (deferred); BIGINT + public UUID column (YAGNI); timestamp/snowflake IDs (rejected — leak ordering/volume).

## Booking idempotency (grill Q7)

- **Spec**: **FR-010c** (normative summary); cancel replay: **FR-018b** (SHOULD).
- **Decision**: Optional **`Idempotency-Key`** header on `POST /appointments`; persist key with request fingerprint and `appointment_id`; **24h** TTL; replay **201** + same body when key and payload match; **400** `IDEMPOTENCY_KEY_REUSED` when key matches but body differs.
- **Fingerprint**: lowercase **SHA-256** hex of canonical UTF-8 JSON per [data-model.md](./data-model.md) § `booking_idempotency` (sorted `CreateAppointmentRequest` fields, UTC `startTime`).
- **Concurrency / failures**: idempotency row **after successful commit only**; parallel same-key requests → one appointment, then **201** replay; prior **409** does not block a later retry and **must not** replay as **201**.
- **Rationale**: [Omni Octo scheduling](https://docs.omniocto.com/platform-api/scheduling/) uses idempotency on booking POST; complements FR-009 concurrency (network retry vs double row).
- **Alternatives**: Required header on every client (rejected — anonymous cURL path); idempotency only in gateway (rejected — in-app for assessment).