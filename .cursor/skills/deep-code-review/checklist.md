# Deep review checklist

Use as a scan list during pass 3. Skip sections with no touched files.

## Logic and API

- [ ] Happy path matches acceptance criteria / spec
- [ ] Null, empty, max size, duplicates, idempotency
- [ ] Error mapping (status codes, exception translation)
- [ ] Backward compatibility for public API and events
- [ ] Time zones and `Instant`/`ZonedDateTime` usage for scheduling domain

## Concurrency and scale

- [ ] Check-then-act races, lost updates
- [ ] Shared mutable state, cache coherency
- [ ] Unbounded memory growth, per-request fan-out
- [ ] Pagination and keyset for large lists

## Security

- [ ] Authentication and authorization on every entry point
- [ ] Parameter binding (no SQL/JPQL concatenation)
- [ ] PII in logs; secrets in repo or config
- [ ] Rate limits on abuse-prone endpoints

## Clean Architecture

- [ ] Dependency rule: domain/application free of framework imports
- [ ] Use cases own orchestration; controllers thin
- [ ] DTOs at boundaries; no entity leakage to JSON
- [ ] Ports for volatile or test-doubles-needed dependencies

## Java (Effective Java)

- [ ] Validation and defensive copies at boundaries
- [ ] `Optional` return only; no `null` collections
- [ ] Money as `BigDecimal`; enum as `STRING` in JPA
- [ ] Concurrency: executors, no alien calls under lock
- [ ] Exceptions: no empty catch; preserve cause

## JPA / Hibernate

- [ ] `FetchType.LAZY`; no accidental EAGER graphs
- [ ] No open-in-view reliance for serialization
- [ ] Transaction boundaries on services; no I/O inside TX
- [ ] Statement count / N+1 verified or test-guarded
- [ ] Migrations and DB constraints align with entities

## Tests

- [ ] Unit tests for domain rules without infrastructure
- [ ] Integration tests for persistence and HTTP contracts where risky
- [ ] Deterministic tests (no wall-clock without control)

## Maintainability

- [ ] Every new line justified (YAGNI)
- [ ] Duplication vs existing helpers in repo
- [ ] Naming matches surrounding package conventions
- [ ] Task/spec traceability when working a numbered task

## Spec Kit

- [ ] Implementation matches `spec.md` acceptance criteria
- [ ] Constitution principles in `.specify/memory/constitution.md` not violated
- [ ] `tasks.md` items reflect actual scope (gaps called out, not silently ignored)