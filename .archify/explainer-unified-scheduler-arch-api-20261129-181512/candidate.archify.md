# Unified Service Scheduler: architecture and API at a glance {#scheduler-overview}

One Spring Boot service, one PostgreSQL database, one OIDC provider. Booking is correct because resource assignment and overlap checks share one transaction, and the database rejects any second overlapping reservation. The API stays small: public reads, authenticated booking, authenticated cancellation.

- One deployable modular monolith keeps transaction boundaries clear.
- Technician and bay are assigned at confirmation, not at later dispatch.
- PostgreSQL exclusion constraints are the final no-double-booking guard.
- OAuth 2.0 scopes and OIDC identity enforce ownership and dealership tenancy.

@answer scope="Design only · no code implemented · assessment scope"
@meta locale=en
@source spec title="Feature specification" path=specs/001-unified-service-scheduler/spec.md
@source constitution title="Project constitution" path=.specify/memory/constitution.md

## What does the platform contain? {#platform}

@architecture id=platform-arch title="Deployment and component view"
| client | Client apps | frontend |
| security | OAuth 2.0 Resource Server | security |
| api | Scheduler API | backend |
| booking | Booking service | backend |
| availability | Availability service | backend |
| db | PostgreSQL 16 | database |
| flyway | Flyway migrations | backend |
| idp | OIDC provider | external |
| ops | Actuator and metrics | backend |
| client > security | Access token | security |
| security > api | Authorized request |
| api > booking | Create or cancel |
| api > availability | Search slots |
| booking > db | Insert appointment | emphasis |
| availability > db | Read free pairs |
| flyway > db | Schema and seed |
| idp > security | Issuer and signing keys | security |
| booking > ops | Booking counters |

@steps id=platform-steps
| client | Client apps | Browser or mobile app calls the API with an access token. | platform-arch | client |
| security | Resource server | Validates signature, issuer, audience and expiry. | platform-arch | security |
| api | Scheduler API | Routes read and write requests to application services. | platform-arch | api |
| booking | Booking service | Runs validation, selection and insert in one transaction. | platform-arch | booking |
| db | PostgreSQL | Stores domain data and enforces overlap constraints. | platform-arch | db |
| idp | OIDC provider | Issues access tokens and publishes signing keys. | platform-arch | idp |

## What happens inside one booking? {#booking-transaction}

@workflow id=booking-flow title="Booking transaction"
| request | Request arrives | external |
| authorize | Check token and scope | security |
| validate | Check policy and ownership | backend |
| select | Find free tech and bay | backend |
| insert | Insert appointment | database |
| overlap | Overlap? | database |
| done | 201 confirmed | external |
| conflict | 409 conflict | external |
| request > authorize | |
| authorize > validate | |
| validate > select | |
| select > insert | | emphasis |
| insert > overlap | |
| overlap > conflict | yes |
| overlap > done | no | emphasis |

@steps id=booking-steps
| request | Request | Caller sends service type, vehicle and desired start time. | booking-flow | request |
| authorize | Authorize | Token must carry the required scope and role. | booking-flow | authorize |
| validate | Validate | Check dealership hours, shifts, skills and bay capability. | booking-flow | validate |
| select | Select | Find one active technician and one suitable free bay. | booking-flow | select |
| insert | Insert | Persist status `CONFIRMED` with both resources assigned. | booking-flow | insert |
| overlap | Guard | Database rejects a second overlapping row. | booking-flow | overlap |
| done | Confirm | Commit returns the appointment with its confirmation code. | booking-flow | done |
| conflict | Reject | No pair found or constraint violated; no partial reservation. | booking-flow | conflict |

## Which endpoints are public? {#public-api}

| Endpoint | Purpose | Result |
| --- | --- | --- |
| `GET /api/v1/dealerships/{id}` | Read dealership details | `200` |
| `GET /api/v1/dealerships/{id}/service-types` | Read service catalog | `200` |
| `GET /api/v1/dealerships/{id}/availability` | Find free slots | `200` |

Availability is advisory. Booking revalidates inside the transaction.

## Which endpoints require a token? {#protected-api}

| Endpoint | Required scope | Result |
| --- | --- | --- |
| `POST /api/v1/appointments` | `appointments:write` | `201` / `409` |
| `GET /api/v1/appointments/{id}` | `appointments:read` | `200` / `404` |
| `POST /api/v1/appointments/{id}/cancel` | `appointments:cancel` | `200` / `409` |
| `GET /api/v1/customers/{id}/vehicles` | `appointments:read` | `200` / `404` |
| `GET /api/v1/appointments` | `appointments:read` | `200` |
| `GET /api/v1/me` | Any valid token | `200` |

Customers may act only on their own records. Staff may act only within their dealership claims. Admins may act across dealerships.

## Why can two users not take the same bay? {#guard}

| Approach | Under concurrency | Verdict |
| --- | --- | --- |
| Application pre-check only | Both requests can pass the same check | {bad:Race} |
| Pessimistic lock | Locks existing rows; new rows still race | {caution:Partial} |
| Optimistic version | A new row has no version to compare | {caution:Weak} |
| PostgreSQL exclusion constraint | Database rejects the second overlap | {good:Chosen} |

The constraint covers `CONFIRMED`, `CHECKED_IN` and `IN_PROGRESS`. Cancellation, completion and no-show release the slot.

## Which decisions define the build? {#decisions}

@facts id=decision-facts
| Runtime | Java 21, Spring Boot 3.5.16 |
| Data | PostgreSQL 16, Flyway migrations |
| Identity | OIDC provider, Keycloak 26.x locally |
| Interval | `[start, end)`, end from fixed service duration |
| Blocking statuses | `CONFIRMED`, `CHECKED_IN`, `IN_PROGRESS` |
| Assignment | One technician and one bay per appointment |
| API style | `/api/v1`, RFC 7807 Problem Details |

@callout id=deferred level=note title="Deferred"
Advisor capacity, guest booking, DMS sync, pricing, parts, loaners, reminders, rescheduling and admin UI are future work.

## What should be verified before implementation? {#checklist}

- [ ] Flyway migrations apply from an empty database.
- [ ] Exclusion constraints reject overlapping technician and bay rows.
- [ ] Concurrent booking tests produce exactly one `201` and zero overlaps.
- [ ] Token tests cover missing, expired, wrong issuer and wrong audience.
- [ ] Customer A cannot read or cancel Customer B's appointment.
- [ ] Advisor A cannot access Dealership B.
- [ ] Cancellation releases the slot for the next availability query.
- [ ] The local stack starts with one documented command.
