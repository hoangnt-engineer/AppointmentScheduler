# Unified Service Scheduler Constitution

## Assessment authority

The **Keyloop Technical Assessment — Scenario A: The Unified Service Scheduler** is the source of truth for **what must be delivered and demonstrated**. This constitution adds **how this repository governs work** without imposing requirements the assessment does not state.

**Scenario A core requirements (mandatory):**

1. **Resource constrained booking** — request an appointment for a specific vehicle, service type, dealership, and desired time.
2. **Real-time availability check** — before confirming, verify availability of both a **ServiceBay** and a **qualified Technician** for the **entire** service duration.
3. **Confirmed appointment record** — persist an appointment associating **customer, vehicle, technician, and service bay**.

**Part 2 (this project): backend** — RESTful API, persistent database; client may be mocked via tests, cURL, or OpenAPI. Design and implementation should **consider** scalability, performance, reliability, maintainability, and observability.

**Deliverables:** System Design Document; working Git repository (README with build/run/test and AI Collaboration Narrative; tests for core business logic); 5–10 minute video.

Ambiguous requirements MUST be resolved with a **reasonable assumption documented in the System Design Document** (per assessment instructions).

## Core Principles

### I. Correctness Before Throughput

Every confirmed appointment MUST associate **customer, vehicle, technician, and service bay** (per assessment). The system MUST verify both the technician and the service bay for the entire **`[start, end)`** service interval before confirmation. A confirmed appointment MUST NOT double-book the same technician or the same bay for overlapping active intervals. A failed booking MUST leave no partial reservation. Correctness and prevention of double-booking take precedence over latency and feature breadth.

**Rationale**: Scenario A exists to replace manual booking with a correct scheduler.

### II. Provable Resource Integrity

Overlap rules for technicians and bays MUST hold under **concurrent** booking requests, not only under sequential tests. Enforcement approach (application transaction, database constraint, or combination) is chosen in `plan.md` and explained in the SDD. Schema changes MUST be versioned. Constraint or conflict results MUST be clear to API clients (e.g. conflict/unavailable responses).

**Rationale**: Real-time availability is meaningless if two confirmations can win the same slot.

### III. Test-First and Evidence-Based Verification

The assessment requires **tests that validate the core business logic**. Every Scenario A invariant MUST have an automated test, including concurrency where double-booking is possible. No test result may be claimed without the executed command and observed outcome. Every defect fix MUST include a regression test.

**Rationale**: Keyloop evaluates technical execution and AI verification discipline.

### IV. Deliverable Quality and Documented Judgment

Work MUST satisfy the three submission artifacts. The README MUST explain how to **build, run, and test** the application and include the **AI Collaboration Narrative**. Material assumptions and trade-offs (architecture, stack, security) belong in the **System Design Document**, not as hidden repo rules. Features SHOULD follow Spec Kit: specification, plan, tasks, implementation.

**Rationale**: Evaluation covers system design, execution, AI engineering, and communication.

## Implementation defaults (this repository, not assessment mandates)

The following are **team choices for implementation** unless the SDD documents otherwise. They are **not** extra assessment requirements:

- Java/Spring, PostgreSQL, Flyway, Docker Compose, OpenAPI, Gradle, Testcontainers, Actuator — see `plan.md` when created.

**Nice to have** (see `spec.md`): extended OAuth hardening (scopes), gateway rate limiting, dealership resource management. Keyloop does **not** mandate JWT; this repository’s baseline MUST include **optional JWT** and anonymous access per `spec.md` **FR-011a**. Service/database topology is chosen in SDD/`plan.md`, not mandated by Keyloop.

## Development Workflow and Quality Gates

1. **Spec first**: `spec.md` reflects Scenario A and deliverables only; extras go to Out of Scope or SDD assumptions.
2. **Plan second**: `plan.md` records architecture, stack, data model, API, and trade-offs; includes a **Constitution Check** against Scenario A and this document.
3. **Tasks third**: `tasks.md` lists ordered work grouped by user story.
4. **Implement fourth**: Incremental delivery with tests; mark tasks complete as work finishes.
5. **Verify before claiming**: Run tests and report actual results.
6. **Document decisions**: Update spec, plan, README, or SDD when behavior or trade-offs change.
7. **Definition of done**: Core booking and availability tests pass; migrations apply; README and OpenAPI (if used) are current; SDD assumptions match the build.

**Quality gates**:

- Automated test suite passes.
- Core business logic and concurrency paths covered.
- No secrets committed.
- README build/run/test instructions work from a clean checkout (per deliverable).

## Governance

This constitution supersedes conflicting local habits. Feature `plan.md` MUST include a Constitution Check against **Scenario A, deliverables, and Core Principles**. Repository-only rules MUST NOT be presented as Keyloop requirements. Any intentional deviation from a principle MUST be recorded in the plan’s complexity or trade-off section with the simpler alternative that was rejected.

When `spec.md` and `plan.md` diverge, `spec.md` is normative for behavior and acceptance; `plan.md` is normative for implementation choices. Update `spec.md` first, then `plan.md`, then code. Record the resolution in the SDD or an ADR so reviewers see one decision trail.

**Amendments** require a documented change (pull request or reviewed edit) that states the reason, affected principles, and migration impact. Update the Sync Impact Report at the top of this file during review; remove that block before the amended constitution is committed.

**Semantic versioning** for this document:

- **MAJOR**: backward-incompatible governance change, principle removal, or principle redefinition.
- **MINOR**: new principle or materially expanded guidance.
- **PATCH**: clarification, wording fix, or non-semantic refinement.

**Compliance** is reviewed when creating or updating `plan.md` and at any material architecture change.

**Version**: 1.1.2 | **Ratified**: 2026-11-28 | **Last Amended**: 2026-11-30