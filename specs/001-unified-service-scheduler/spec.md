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

The Unified Service Scheduler replaces manual dealership service booking. A user requests an appointment for a vehicle, service type, dealership, and start time. The system checks that a qualified technician and a suitable service bay are free for the full service duration, then persists a confirmed appointment linking customer, vehicle, technician, and service bay. By default the server assigns an eligible technician–bay pair; the client may optionally request a specific pair when provided.

## Clarifications

### Session 2026-11-28

- Q: When confirming a booking, must the client name technician and bay, or does the server assign them? → A: **Default server auto-assignment**; client **may optionally** supply `technicianId` and `serviceBayId` to request that pair. If both ids are omitted, server selects an eligible free pair. If both are present, server validates and books that pair only (no substitution). If exactly one id is present, reject the request with a validation error.
- Q: For the baseline, how are “qualified technician” and “suitable service bay” defined for a service type? → A: Technician must hold **every skill** required by the service type; service bay must **explicitly support** that service type (via seed/reference data). Shift, opening-hours, and active/inactive flags are **not** part of the baseline eligibility rule unless added later.
- Q: How should the REST API expose real-time availability for the baseline? → A: **Both** a dedicated availability operation **and** a booking operation; booking MUST **re-validate** availability immediately before persisting (same rules as availability), so a stale pre-check cannot confirm a taken slot.
- Q: How is the **customer** on the appointment determined? → A: **(1)** If the caller is **authenticated** (non-anonymous access token), use the **customer identity from the token**; it MUST match the vehicle’s linked customer or the request is rejected. **(2)** Else if the client sends optional **`customerId`** (customer info), use it only when it **matches** the vehicle’s linked customer; otherwise reject. **(3)** Else (anonymous / no customer fields), set appointment customer to the **vehicle’s linked customer**. `customerId` is never required when the vehicle uniquely implies the owner.
- Q: Should back-to-back appointments on the same technician or bay be allowed, and what do real shops do? → A: **Conflict detection** uses half-open **`[start, end)`** intervals (start inclusive, end exclusive), so adjacent appointments (first ends exactly when second starts) **do not overlap** and both MAY be confirmed when **`scheduling.turnover-minutes = 0`** (Keyloop gate profile). **Real workshops** often add a **turnover buffer** (commonly **15–30 minutes**) between offered slots — implemented as **FR-025 (P2)** after Keyloop-ready, default **15** in shop-impress config (see plan Phase 13).

### Session 2026-11-28 (Grill — confirmed)

- **Access**: Same REST routes; **anonymous** allowed; **optional Bearer JWT**; invalid or expired JWT → **401**; valid JWT applies FR-006a customer rules.
- **Concurrency**: **Pessimistic** row locks (`FOR UPDATE`) on technician and bay in **ascending id order** within one transaction; overlap or lost race → **409** with stable code; DB exclusion constraints **not** required.
- **Auto-assign tie-break**: **lowest `technicianId`**, then **lowest `serviceBayId`** among eligible free pairs.
- **Availability**: **Range slot list** and **single-slot** check; range lists only starts where **full service duration** fits and an eligible pair exists.
- **Errors**: **RFC 7807** Problem Details with stable machine-readable codes (e.g. `BOOKING_CONFLICT`).
- **Seed minimum**: one dealership, ≥2 technicians, ≥2 bays, ≥2 service types (one skill-gated).
- **Reference implementation** (SDD choice, not Keyloop mandate): Spring Boot API, PostgreSQL, Docker Compose, Keycloak for JWT/Swagger demo; may extend to multiple deployables if scope warrants.
- **Deferred**: **API gateway rate limiting** (not in application code); turnover buffer in slot generation.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Request and confirm a booking (Priority: P1)

**Maps to:** Scenario A requirements 1 and 3.

A user submits a booking for a vehicle, service type, dealership, and desired start time, with or without a Bearer JWT. The client may omit technician and bay (server auto-assigns per tie-break rules) or include both ids to book that specific pair. The system verifies availability for the full duration under a transactional lock, then creates a confirmed appointment.

**Independent Test**: With seeded vehicle, service type, dealership, free technician, and free bay, submit a valid booking. Verify the persisted appointment includes customer, vehicle, technician, and service bay.

**Acceptance Scenarios**:

1. **Given** a qualified technician and suitable bay are free for the entire interval, **When** a valid booking request arrives, **Then** a confirmed appointment is created with customer, vehicle, technician, and service bay.
2. **Given** no qualified technician–bay pair is free, **When** a booking request arrives, **Then** the request is rejected with a clear reason and no appointment is stored.
3. **Given** two concurrent requests for the same resource, **When** both are processed, **Then** at most one appointment is confirmed for that overlapping interval.
4. **Given** vehicle, service type, or dealership references are inconsistent (e.g. vehicle not at the requested dealership), **When** a booking request arrives, **Then** the request is rejected.
5. **Given** technician and bay ids are omitted, **When** multiple eligible pairs are free, **Then** the server assigns the pair with lowest `technicianId`, then lowest `serviceBayId`, and confirms the appointment.
6. **Given** both technician and bay ids are specified, **When** that pair is eligible and free for the full duration, **Then** the appointment uses that pair.
7. **Given** only one of technician or bay id is specified, **When** a booking request arrives, **Then** the request is rejected with a validation error.
8. **Given** the only technician lacks a required skill for the service type, **When** a booking request arrives, **Then** the request is rejected.
9. **Given** the only bay does not support the service type, **When** a booking request arrives, **Then** the request is rejected.
10. **Given** no token and no `customerId`, **When** a valid booking for a vehicle succeeds, **Then** the appointment customer is the vehicle’s linked customer.
11. **Given** optional `customerId` that does not match the vehicle’s linked customer, **When** a booking request arrives, **Then** the request is rejected.
12. **Given** an authenticated token for Customer A and a vehicle owned by Customer B, **When** a booking is attempted, **Then** the request is rejected.
13. **Given** an expired or malformed Bearer token, **When** a booking request arrives, **Then** the response is **401**.
14. **Given** concurrent bookings on the same resource, **When** one wins the lock, **Then** the other receives **409** and no partial appointment exists.

---

### User Story 2 - Real-time availability before confirm (Priority: P1)

**Maps to:** Scenario A requirement 2.

Before confirmation, the client uses **(1)** a **range** availability operation returning bookable start times for a date range and **(2)** a **single-slot** check for one start time. Only starts where the **full** service duration fits with an eligible technician–bay pair are returned (FR-010, FR-010b), using the same qualification and overlap rules as booking. **Keyloop submission gate (US1–US3):** shop **opening hours (FR-024)** and **turnover buffer (FR-025)** are **not** required before deliverables at **T056**; they ship in the **P2 shop-realism** slice (plan Phase 13). The **booking operation** re-validates under lock at confirm time (FR-010a).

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

### User Story 6 - Cancel a confirmed appointment (Priority: P4)

**Maps to:** FR-018. **Lower priority** — after MVP and availability (US1–US2); not required for Keyloop Scenario A minimum, but in product scope.

A customer (or authenticated caller with matching ownership) cancels a **CONFIRMED** appointment. The slot is released so availability and booking may use the technician and bay again.

**Independent Test**: Book → cancel → same slot bookable again; cancelled row retains history with status **CANCELLED**.

**Acceptance Scenarios**:

1. **Given** a **CONFIRMED** appointment the caller may access, **When** cancel is requested, **Then** status becomes **CANCELLED** and the interval no longer blocks overlap checks.
2. **Given** an unknown appointment id, **When** cancel is requested, **Then** the response is **404**.
3. **Given** an appointment already **CANCELLED**, **When** cancel is requested again, **Then** the response is idempotent **200** with the same **CANCELLED** body (no state change).
4. **Given** Customer A’s token, **When** cancel is attempted for Customer B’s appointment, **Then** the response is **403** with a stable problem code (appointment id is known but access denied).
5. **Given** a successful cancel, **When** availability is queried for the former interval, **Then** the resources may appear bookable again.

---

### User Story 7 - Reschedule a confirmed appointment (Priority: P4)

**Maps to:** FR-019. **Lower priority** — same tier as US6; implements “update” as a new time (and optional resource pair) with the same locking rules as booking.

A caller reschedules a **CONFIRMED** appointment to a new **startTime** (optional **technicianId** / **serviceBayId** with together-or-neither rule). The system re-validates eligibility and overlap for the new interval **before** updating the row (or rejects). The appointment id is preserved.

**Independent Test**: Book at T1 → reschedule to T2 → read shows new interval; book at T1 succeeds; overlapping reschedule → **409**.

**Acceptance Scenarios**:

1. **Given** a **CONFIRMED** appointment and a free eligible pair for the new interval, **When** reschedule is requested, **Then** `start_at` / `end_at` (and resources if changed) update and status stays **CONFIRMED**.
2. **Given** the new interval conflicts with another **CONFIRMED** appointment, **When** reschedule is attempted, **Then** **409** and the original appointment is unchanged.
3. **Given** invalid reschedule input (only one of technician/bay ids, bad references), **When** reschedule is attempted, **Then** **400** with validation problem.
4. **Given** a **CANCELLED** appointment, **When** reschedule is attempted, **Then** **409** with a stable code (e.g. `APPOINTMENT_NOT_CONFIRMABLE`).
5. **Given** concurrent reschedule and booking on the same slot, **When** both run, **Then** at most one wins (same concurrency guarantees as US1).

---

### Edge Cases

Summary only — **full catalog** (flows F0–F9, index A–I, quickstart map): [user-flows-and-edge-cases.md](./user-flows-and-edge-cases.md).

- **Adjacent** appointments on the same technician or bay (end of first = start of second) — allowed under `[start, end)`.
- **Overlapping** intervals (any shared interior time) — rejected.
- Service duration spans multiple hours.
- No qualified technician or no suitable bay.
- Two simultaneous bookings competing for the same technician or bay.
- Invalid or unknown vehicle, service type, or dealership references.
- Booking with only `technicianId` or only `serviceBayId` (must send both or neither).
- Technician missing one or more skills required by the service type.
- Bay not linked as supporting the requested service type.
- Token customer identity inconsistent with vehicle owner.
- Optional `customerId` inconsistent with vehicle owner.
- Stale availability check followed by **409** on book; idempotency key reuse; cancel/reschedule ownership; lock timeout; **CANCELLED** excluded from overlap.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST accept a service appointment request for a **vehicle**, **service type**, **dealership**, and desired **start time**; **technicianId** and **serviceBayId** are **optional** and must be provided **together or not at all**.
- **FR-001a**: If **neither** resource id is sent, System MUST **auto-assign** an eligible technician and service bay that are free for the full interval, choosing the pair with **lowest `technicianId`**, then **lowest `serviceBayId`** when multiple pairs qualify.
- **FR-001b**: If **both** resource ids are sent, System MUST book **only** that pair when eligible and free; System MUST NOT substitute a different pair.
- **FR-001c**: If **exactly one** resource id is sent, System MUST reject the request with a validation error.
- **FR-002**: System MUST derive **end time** from the service type duration (or documented rule in SDD).
- **FR-003**: System MUST verify a **qualified Technician** is available for the **entire** `[start, end)` interval before confirmation. A technician is **qualified** when they belong to the dealership and hold **every skill** required by the service type.
- **FR-004**: System MUST verify a **ServiceBay** is available for the **entire** `[start, end)` interval before confirmation. A bay is **suitable** when it belongs to the dealership and **explicitly supports** the service type in reference data.
- **FR-005**: System MUST NOT confirm a booking unless **both** FR-003 and FR-004 pass.
- **FR-006**: System MUST persist a confirmed **Appointment** linking **customer, vehicle, technician, and service bay**.
- **FR-006a**: System MUST resolve the appointment **customer** in this order: **(1)** authenticated caller’s customer identity from the access token when present; **(2)** else optional request **`customerId`** when present; **(3)** else the **vehicle’s linked customer**. In cases (1) and (2), the resolved customer MUST equal the vehicle’s linked customer or the request MUST be rejected.
- **FR-006b**: **`customerId`** on the booking request is **optional**; when omitted and the call is anonymous, FR-006a step (3) applies without error.
- **FR-007**: System MUST prevent overlapping confirmed appointments on the same technician using **`[start, end)`** semantics (adjacent intervals that touch only at the end/start boundary do not overlap).
- **FR-008**: System MUST prevent overlapping confirmed appointments on the same service bay using the same **`[start, end)`** rule as FR-007.
- **FR-009**: System MUST handle concurrent booking attempts without double-booking the same resource, using a **single database transaction** with **pessimistic locks** on the selected technician and service bay rows (`FOR UPDATE`), acquired in **ascending id order**, and a configured **lock timeout** (documented in `plan.md`).
- **FR-009a**: Database-level exclusion constraints are **not** required; **appointment overlap** MUST be validated inside the locked transaction by querying existing **confirmed** appointments for the same technician and same service bay where the interval overlaps `[start, end)` under half-open semantics.
- **FR-009b**: Locking technician/bay rows alone is insufficient; the overlap query on **appointments** MUST run before insert in the same transaction.
- **FR-010**: System MUST expose **two** REST availability operations: **(a)** date-range **slot list** and **(b)** **single start-time** bookability check, both using the same qualification and overlap rules as booking.
- **FR-010b**: Range slot lists MUST include only start times where the **entire** service duration fits and at least one eligible technician–bay pair is free for `[start, end)`.
- **FR-010a**: The **booking operation** MUST **re-validate** technician–bay eligibility and non-overlap for the full interval immediately before persist; a successful availability response does not guarantee booking without this check.
- **FR-010c**: `POST /appointments` MAY accept optional **`Idempotency-Key`**; when present, within **24h** retention, duplicate key and **matching request body** (per request fingerprint in [data-model.md](./data-model.md) § `booking_idempotency`) MUST **replay** the stored **201** response without a second appointment row; same key with **different body** MUST return **400** with stable code **`IDEMPOTENCY_KEY_REUSED`**. Canonical detail: [plan.md](./plan.md) booking transaction step 9, [research.md](./research.md) grill Q7.
  - **Persistence timing**: an idempotency row is written **only after** a successful **201** commit; **409**, **400**, and other non-success outcomes **MUST NOT** create or update a replay record—later retries with the same key and body **re-attempt** booking and **MUST NOT** treat a prior conflict as a successful replay.
  - **Concurrent same key**: parallel `POST`s with the same `Idempotency-Key` and matching fingerprint MUST yield **at most one** appointment row; after the success record exists, concurrent or subsequent duplicates **MUST replay** the stored **201** (same transaction/locking story as FR-009; `UNIQUE(idempotency_key)` on [data-model.md](./data-model.md)).
- **FR-011**: System MUST return **RFC 7807** Problem Details with **stable error codes** for validation failures, unavailability, and conflicts (e.g. `BOOKING_CONFLICT` → HTTP **409**).
- **FR-011a**: API routes MUST support **anonymous** calls and **optional** `Authorization: Bearer` JWT on the same endpoints; missing token uses anonymous customer resolution; **invalid** token MUST yield **401**.
- **FR-018**: System MUST allow cancellation of a **CONFIRMED** appointment via API; cancelled appointments MUST NOT participate in overlap checks; status MUST become **CANCELLED** (see [data-model.md](./data-model.md)).
- **FR-018a**: Cancel MUST enforce the same **customer ownership** rules as booking (FR-006a) when a JWT or optional `customerId` is used.
- **FR-018b**: Cancel SHOULD support optional **`Idempotency-Key`** with the same replay semantics as booking (24h, same response body).
- **FR-019**: System MUST allow rescheduling a **CONFIRMED** appointment to a new start time (and optional resource pair per FR-001c), re-validating eligibility and overlap under **pessimistic lock** in one transaction before persisting the new interval.
- **FR-019a**: Reschedule MUST preserve appointment **id**; failed reschedule MUST leave the prior confirmation unchanged.
- **FR-020**: System SHOULD expose **GET** appointment by id for integrators (read own appointment); same ownership rules as cancel.
- **FR-021**: System SHOULD expose **GET** `/dealerships/{id}` returning dealership profile for integrators (read-only; seed-backed).
- **FR-022**: System SHOULD expose **GET** `/dealerships/{id}/service-types` listing bookable service types for that dealership.
- **FR-023**: System SHOULD expose **GET** `/appointments` listing appointments visible to the caller (filter by resolved customer; optional `status` query).
- **FR-024** *(P2 — after Keyloop-ready gate)*: System MUST NOT offer or confirm a slot unless the **entire** appointment interval falls within **dealership opening hours** for that local calendar day (use `dealership.timezone` IANA id; weekly rules in reference data — see [data-model.md](./data-model.md)). **Not required** for Scenario A minimum at **T056**.
- **FR-025** *(P2 — after Keyloop-ready gate)*: System MUST treat each **CONFIRMED** appointment as blocking technician and bay for **`[start, end + turnover)`** where `turnover` is configurable (`scheduling.turnover-minutes`). **Keyloop / CI profile:** default **0** (adjacent `[start, end)` touch allowed — aligns grill “no turnover in baseline slot generation”). **Shop-impress profile:** default **15** minutes. **Not required** for Scenario A minimum at **T056**.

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
- **Vehicle** — vehicle being serviced; linked to exactly one **customer** for baseline booking resolution.
- **Dealership** — service location.
- **ServiceType** — work type with duration and a set of **required skills**.
- **Skill** — qualification tag; service types require a set; technicians hold a set.
- **Technician** — dealership employee with assigned skills; must satisfy all required skills for eligibility.
- **ServiceBay** — physical bay; eligibility via explicit **supported service types**.
- **Appointment** — confirmed record: customer, vehicle, technician, service bay, interval, status.

## Success Criteria *(mandatory)*

- **SC-001**: 100% of confirmed appointments in tests include customer, vehicle, technician, and service bay.
- **SC-002**: Automated tests demonstrate **no double-booking** of the same technician or bay under concurrent attempts.
- **SC-003**: Availability or booking rejects any slot where either resource is unavailable for the **full** service duration.
- **SC-004**: README instructions allow a reviewer to build, run, and execute tests without unpublished setup.
- **SC-005**: Rejected bookings return RFC 7807 Problem Details with an understandable reason and stable code.
- **SC-006**: Concurrent booking tests show exactly one success and **409** (or equivalent conflict code) for the loser when competing for the same resource.
- **SC-007** *(P4, when US6 implemented)*: After cancel, the freed interval appears in availability (or a subsequent book at that time succeeds).
- **SC-008** *(P4, when US7 implemented)*: Reschedule tests show interval change with no double-book on the new slot under concurrency.

## Assumptions *(document matching assumptions in SDD)*

- **Qualified technician**: holds **all** skills required by the service type; same dealership as the request.
- **Suitable bay**: listed as **supporting** the service type; same dealership as the request.
- Customer and vehicle exist in seed or reference data; onboarding is not required by Scenario A.
- Each vehicle has a linked customer; booking may be anonymous (no token) using vehicle-only requests.
- Optional `customerId` is for explicit confirmation or integrator use; **optional JWT** validated when `Authorization` is present (Keycloak/JWKS in reference implementation).
- One technician and one bay per confirmed appointment; assignment is server-chosen by default with optional client-specified pair.
- Appointment intervals are **`[start, end)`**; turnover buffers between offered slots are optional shop policy, not part of Scenario A minimum.
- Implementation stack and deployment topology are **not** fixed by Keyloop; see **Reference implementation targets** below and `plan.md`.

## Reference implementation targets *(SDD — not Keyloop requirements)*

Chosen approach for this assessment repository (may evolve if scope warrants):

- Spring Boot REST API, PostgreSQL, Docker Compose, Keycloak for JWT validation and Swagger PKCE demos.
- README prioritizes **anonymous** cURL; JWT path shown via Compose and integration tests.
- **Not** a permanent constraint on service count, database count, or monolith vs distributed layout.

## Nice to Have (Future Release)

Not required for the Keyloop baseline. Baseline includes **optional JWT** (FR-011a) and anonymous access; items below extend beyond that minimum.

### User Story 4 - Extended OAuth hardening (Priority: P4, deferred)

**Independent Test**: Under-scoped token → 403; PKCE walkthrough for video; wrong-audience token → 401.

**Acceptance Scenarios**:

1. **Given** a valid token without required scope, **When** a booking is attempted, **Then** the response is 403.
2. **Given** interactive OpenAPI with PKCE against Keycloak, **When** used locally, **Then** obtain a token and complete a booking.
3. **Given** a token with wrong audience, **When** presented, **Then** the response is 401.

### User Story 5 - Manage dealership scheduling resources (Priority: P5, deferred)

Authorized managers maintain technicians, bays, service catalog, shifts, and closures so booking rules reflect the workshop without redeploying seed data.

**Independent Test**: Add an active bay and technician eligible for a service type. Verify availability and booking use them. Deactivate a bay; verify new bookings cannot use it.

**Acceptance Scenarios**:

1. **Given** a manager for Dealership A, **When** they add an active bay supporting a service type, **Then** availability and booking may assign that bay.
2. **Given** a manager for Dealership A, **When** they deactivate a technician with no active appointments, **Then** that technician is excluded from new assignments.
3. **Given** a manager for Dealership A, **When** they change Dealership B resources, **Then** access is denied.

### Turnover buffer (Priority: P2 — shop realism, FR-025)

Implemented via **`[start, end + turnover)`** blocking window (default **15** minutes). Config **`scheduling.turnover-minutes=0`** restores Keyloop-style adjacent bookings for demos/tests.

### API gateway rate limiting (Priority: P5, deferred)

Per-IP or per-client rate limits on book and availability at an **API gateway** (not inside the Spring application). Document limits in SDD when introduced.

## Out of Scope *(mandatory baseline)*

- **Keyloop Scenario A minimum** still excludes cancel/reschedule from *submission gating* — see US6/US7 (P4). Implementation is in repo scope but **after** US1–US3.
- Waitlists, payments, DMS, parts, reminders, admin UI.
- Mandated modular monolith or banned microservices/Kafka/Kubernetes.
- Mandated technology versions (Java, PostgreSQL, Keycloak, etc.) — implementation choices for `plan.md`/SDD.
- Frontend application (backend path selected; UI not required).
- Video production details (deliverable outside this spec’s acceptance tests).

## Dependencies

- Persistent relational (or equivalent) database per Part 2.
- Seed or migration data: at minimum **one dealership**, **≥2 technicians**, **≥2 bays**, **≥2 service types** (one requiring a rare skill), plus customers and vehicles for booking demos and concurrency tests.

## Decisions Resolved *(plan 2026-11-28)*

- **Availability slot payload**: Each bookable slot in the **range** response includes **`startTime`**, **`endTime`**, and the **`technicianId` / `serviceBayId`** pair the server would auto-assign for that start (same tie-break as booking).
- **Single-slot check** response includes **`bookable`** (boolean) and, when true, the resolved pair ids.
- **Range stepping**: Iterate candidate starts at **`durationMinutes`** of the service type from range `from` (aligned instants); omit any start where no eligible free pair exists for `[start, end)`.
- **Booking transaction order** (see `plan.md`): resolve pair → lock technician then bay by ascending id → overlap queries on appointments → insert → commit.
- **Observability (P-1)**: Spring Boot Actuator **health** and **readiness**; structured logs; Micrometer counter **`booking.conflicts`**.
- **JWT customer claim (P-2)**: Map realm user to customer via claim **`customer_id`** (fallback: **`sub`** only if it matches seeded customer external id — document in SDD).
- **Availability range limit (P-3)**: Max **31 days** per range request; exceed → **400** with stable problem code.
- **SDD location (P-4)**: **`docs/system-design.md`** is the System Design Document for Keyloop Part 1.
- **Domain value types (implementation)**: **`ServiceInterval`** (`[start, end)`) and **`TechnicianBayPair`** model dual-resource booking; normative behavior remains FR-001–005, FR-007–010 — see [plan.md](./plan.md), [tasks.md](./tasks.md) **T117**, SDD §4.0.

## Decisions Still Pending

None — defaults accepted 2026-11-28.