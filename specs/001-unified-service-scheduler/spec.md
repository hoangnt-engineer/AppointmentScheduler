# Feature Specification: Unified Service Scheduler (Keyloop Scenario A)

**Feature Branch**: `001-unified-service-scheduler`

**Created**: 2026-11-28

**Status**: Draft

**Input**: Keyloop Technical Assessment — Scenario A: The Unified Service Scheduler; Part 2: **backend** implementation.

## Assessment authority *(source of truth)*

This specification is derived only from the Keyloop Technical Assessment brief. Anything not listed here is **out of scope** for mandatory requirements unless recorded as an **SDD assumption** (assessment allows reasonable assumptions when ambiguous).

### Scenario A — core requirements

1. **Resource constrained booking** — Allow a user to request a service appointment for a specific **vehicle**, **service type**, and **dealership** at a desired time.
2. **Real-time availability check** — Before confirming, check availability of both a **ServiceBay** and a **qualified Technician** for the **entire** service duration.
3. **Confirmed appointment record** — On success, create a persistent **Appointment** associating **customer, vehicle, technician, and service bay**.

### Part 2 — service implementation (backend)

- Expose a **RESTful API** and use a **persistent database**.
- Mock or stub the client layer with a **test harness**, **cURL examples**, and/or **OpenAPI**.
- **Build for the future:** design and implementation should **consider** scalability, performance, reliability, maintainability, and observability (document choices in the SDD).

### Deliverables & submission

1. **System Design Document** — architectural plan (assumptions documented here when unclear).
2. **Working code** — Git repository with:
   - **README.md** — build, run, test instructions.
   - **AI Collaboration Narrative** section in the README.
   - **Tests** validating **core business logic**.
3. **Video (5–10 minutes)** — intro, design/implementation walkthrough, AI story, demo, learnings (not specified in this repo spec).

## Overview

The Unified Service Scheduler replaces manual dealership service booking. A user requests an appointment for a vehicle, service type, dealership, and start time. The system checks that a qualified technician and a suitable service bay are free for the full service duration, then persists a confirmed appointment linking customer, vehicle, technician, and service bay.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Request and confirm a booking (Priority: P1)

**Maps to:** Scenario A requirements 1 and 3.

A user submits a booking for a vehicle, service type, dealership, and desired start time. The system assigns or selects a qualified technician and an available service bay for the full duration, then creates a confirmed appointment.

**Independent Test**: With seeded vehicle, service type, dealership, free technician, and free bay, submit a valid booking. Verify the persisted appointment includes customer, vehicle, technician, and service bay.

**Acceptance Scenarios**:

1. **Given** a qualified technician and suitable bay are free for the entire interval, **When** a valid booking request arrives, **Then** a confirmed appointment is created with customer, vehicle, technician, and service bay.
2. **Given** no qualified technician–bay pair is free, **When** a booking request arrives, **Then** the request is rejected with a clear reason and no appointment is stored.
3. **Given** two concurrent requests for the same resource, **When** both are processed, **Then** at most one appointment is confirmed for that overlapping interval.
4. **Given** the requested interval exceeds available duration (e.g. service longer than remaining shift), **When** a booking request arrives, **Then** the request is rejected.

---

### User Story 2 - Real-time availability before confirm (Priority: P1)

**Maps to:** Scenario A requirement 2.

Before confirmation, the user or client can determine whether a slot can succeed by checking availability of both a service bay and a qualified technician for the entire service duration (explicit availability API and/or checks inside the booking flow).

**Independent Test**: Seed busy and free resources. Query availability or attempt booking. Verify no confirmation without both resources free for the full duration.

**Acceptance Scenarios**:

1. **Given** both resources are free for the full duration, **When** availability is evaluated, **Then** the slot is reported as bookable (or booking succeeds).
2. **Given** the bay is free but no qualified technician is free for the full duration, **When** availability is evaluated, **Then** the slot is not bookable.
3. **Given** the technician is free but no suitable bay is free for the full duration, **When** availability is evaluated, **Then** the slot is not bookable.
4. **Given** availability was true, **When** another booking consumes the resources before confirm, **Then** the later request fails without double-booking.

---

### User Story 3 - Backend deliverable and verification (Priority: P1)

**Maps to:** Part 2 backend and submission code artifact.

A reviewer clones the repository, follows the README, runs the API against a persistent database, exercises booking and availability via tests and/or cURL/OpenAPI, and runs automated tests for core business logic.

**Independent Test**: Clean checkout → build → run → execute documented test command → at least one successful booking test and one rejection/conflict test pass.

**Acceptance Scenarios**:

1. **Given** the README instructions, **When** followed on a clean environment, **Then** the application and database start and the API accepts booking requests.
2. **Given** the test suite, **When** executed, **Then** core booking, availability, and concurrency/double-booking rules are covered.
3. **Given** the repository, **When** opened, **Then** an OpenAPI spec and/or cURL examples demonstrate the REST API without requiring a custom UI.

---

### Edge Cases

- Overlapping vs adjacent appointments on the same technician or bay.
- Service duration spans multiple hours.
- No qualified technician or no suitable bay.
- Two simultaneous bookings competing for the same technician or bay.
- Invalid or unknown vehicle, service type, or dealership references.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST accept a service appointment request for a **vehicle**, **service type**, **dealership**, and desired **start time**.
- **FR-002**: System MUST derive **end time** from the service type duration (or documented rule in SDD).
- **FR-003**: System MUST verify a **qualified Technician** is available for the **entire** `[start, end)` interval before confirmation.
- **FR-004**: System MUST verify a **ServiceBay** is available for the **entire** `[start, end)` interval before confirmation.
- **FR-005**: System MUST NOT confirm a booking unless **both** FR-003 and FR-004 pass.
- **FR-006**: System MUST persist a confirmed **Appointment** linking **customer, vehicle, technician, and service bay**.
- **FR-007**: System MUST prevent overlapping confirmed appointments on the same technician.
- **FR-008**: System MUST prevent overlapping confirmed appointments on the same service bay.
- **FR-009**: System MUST handle concurrent booking attempts without double-booking the same resource.
- **FR-010**: System MUST expose **real-time availability** for a requested slot or equivalent pre-confirm check (REST).
- **FR-011**: System MUST return clear errors for validation failures, unavailability, and conflicts.

### Part 2 — API and persistence

- **FR-012**: System MUST expose a **RESTful API**.
- **FR-013**: System MUST use a **persistent database** for appointments and supporting data.
- **FR-014**: System MUST ship **automated tests** covering **core business logic** (booking, availability, no double-book).
- **FR-015**: System MUST document **build, run, and test** steps in **README.md**.
- **FR-016**: README MUST include an **AI Collaboration Narrative** section.
- **FR-017**: Client layer MAY be limited to tests, cURL, and/or OpenAPI (no custom UI required).

### Build for the future *(consider — document in SDD)*

- **NFR-001**: Document how the design considers **reliability** (e.g. failure modes, transactional booking).
- **NFR-002**: Document how the design considers **maintainability** and **observability** (e.g. health, logging, metrics) at a level appropriate to the assessment.

### Key Entities

- **Customer** — person associated with the appointment.
- **Vehicle** — vehicle being serviced.
- **Dealership** — service location.
- **ServiceType** — work type with duration; defines what “qualified” means for technicians and bays.
- **Technician** — resource that must be qualified for the service.
- **ServiceBay** — physical bay resource.
- **Appointment** — confirmed record: customer, vehicle, technician, service bay, interval, status.

## Success Criteria *(mandatory)*

- **SC-001**: 100% of confirmed appointments in tests include customer, vehicle, technician, and service bay.
- **SC-002**: Automated tests demonstrate **no double-booking** of the same technician or bay under concurrent attempts.
- **SC-003**: Availability or booking rejects any slot where either resource is unavailable for the **full** service duration.
- **SC-004**: README instructions allow a reviewer to build, run, and execute tests without unpublished setup.
- **SC-005**: Rejected bookings return an understandable reason.

## Assumptions *(document matching assumptions in SDD)*

- “Qualified technician” and “suitable bay” are defined by rules tied to **ServiceType** (skills, bay capability); exact rules are an SDD assumption if the brief is silent.
- Customer and vehicle exist in seed or reference data; onboarding is not required by Scenario A.
- One technician and one bay per confirmed appointment.
- Implementation stack, security model, and deployment shape are **not** fixed by Keyloop; if used, document in SDD.

## Nice to Have (Future Release)

Not required for the Keyloop baseline. Implement only after Scenario A deliverables pass. Baseline uses seed data and unsecured or simplified API access unless promoted in the SDD.

### User Story 4 - Secure access with OAuth 2.0 and OIDC (Priority: P4, deferred)

API clients obtain access tokens from an external OIDC provider (e.g. Keycloak). The Scheduler API acts as an OAuth 2.0 **resource server** (validates JWT via JWKS); it does not issue tokens or host a custom auth service.

**Independent Test**: Call protected endpoints with no token, invalid token, and valid token with required scope. Verify 401/403 as appropriate. Booking with valid customer token succeeds.

**Acceptance Scenarios**:

1. **Given** no access token, **When** a protected endpoint is called, **Then** the response is 401.
2. **Given** a valid token without required scope, **When** a protected booking is attempted, **Then** the response is 403.
3. **Given** authorization code flow with PKCE in OpenAPI/Swagger, **When** used locally, **Then** a test client can obtain a token and call the API.
4. **Given** the API, **When** validating tokens, **Then** it checks signature, issuer, audience, and expiry; tokens are not logged.

### User Story 5 - Manage dealership scheduling resources (Priority: P5, deferred)

Authorized managers maintain technicians, bays, service catalog, shifts, and closures so booking rules reflect the workshop without redeploying seed data.

**Independent Test**: Add an active bay and technician eligible for a service type. Verify availability and booking use them. Deactivate a bay; verify new bookings cannot use it.

**Acceptance Scenarios**:

1. **Given** a manager for Dealership A, **When** they add an active bay supporting a service type, **Then** availability and booking may assign that bay.
2. **Given** a manager for Dealership A, **When** they deactivate a technician with no active appointments, **Then** that technician is excluded from new assignments.
3. **Given** a manager for Dealership A, **When** they change Dealership B resources, **Then** access is denied.

## Out of Scope *(mandatory baseline)*

- Cancellation, rescheduling, waitlists, payments, DMS, parts, reminders, admin UI.
- Mandated modular monolith or banned microservices/Kafka/Kubernetes.
- Mandated technology versions (Java, PostgreSQL, Keycloak, etc.) — implementation choices for `plan.md`/SDD.
- Frontend application (backend path selected; UI not required).
- Video production details (deliverable outside this spec’s acceptance tests).

## Dependencies

- Persistent relational (or equivalent) database per Part 2.
- Seed or migration data for dealerships, service types, technicians, bays, customers, and vehicles sufficient to demo booking.

## Decisions Pending Confirmation *(SDD)*

- Definition of “qualified” technician and supported bay for each service type.
- Whether availability is a dedicated endpoint, embedded in a single book call, or both.
- Observability and stack choices for the reference implementation.