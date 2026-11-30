# Unified Service Scheduler: implementation task list {#task-overview}

Eight ordered work packages. Start with foundation, end with hardening. Booking and security are the critical path; documentation and observability come after behavior is proven.

- Each phase leaves the app runnable and testable.
- Database constraints land before booking logic depends on them.
- Security is wired before authenticated endpoint tests.
- Verification closes every phase before the next one starts.

@answer scope="Implementation checklist · design approved · no code written yet"
@meta locale=en
@source spec title="Feature specification" path=specs/001-unified-service-scheduler/spec.md
@source constitution title="Project constitution" path=.specify/memory/constitution.md

## What is the work order? {#task-phases}

@workflow id=phase-flow title="Eight implementation phases"
| lane core | Core platform |
| lane domain | Domain and API |
| lane delivery | Delivery and hardening |
| foundation | Foundation | backend | core |
| schema | Domain and schema | database | core |
| booking | Booking core | backend | domain |
| reads | Availability and catalog | backend | domain |
| security | OAuth 2.0 and OIDC | security | domain |
| tests | Automated tests | backend | delivery |
| docs | Documentation | backend | delivery |
| hardening | Hardening | backend | delivery |
| foundation > schema | |
| schema > booking | | emphasis |
| booking > reads | |
| reads > security | |
| security > tests | | emphasis |
| tests > docs | |
| docs > hardening | |

@steps id=phase-steps
| foundation | Foundation | Add Gradle wrapper, Spring Boot app, Flyway, Actuator and Compose. | phase-flow | foundation |
| schema | Domain and schema | Create entities, baseline migration, constraints and seed data. | phase-flow | schema |
| booking | Booking core | Add validation, resource selection, one transaction and `409` mapping. | phase-flow | booking |
| reads | Availability and catalog | Expose free slots, service catalog and customer vehicles. | phase-flow | reads |
| security | OAuth 2.0 and OIDC | Wire Keycloak, resource server, scopes, roles and tenancy. | phase-flow | security |
| tests | Automated tests | Cover units, integration, concurrency, security and contracts. | phase-flow | tests |
| docs | Documentation | Publish OpenAPI, quickstart, decisions and assumptions. | phase-flow | docs |
| hardening | Hardening | Add structured logs, metrics, error consistency and perf checks. | phase-flow | hardening |

## What does each phase deliver? {#task-detail}

| Phase | Deliverables | Exit check |
| --- | --- | --- |
| 1 · Foundation | Gradle wrapper, Spring Boot app, config, Compose, Actuator | App starts; health returns `UP` |
| 2 · Domain and schema | Entities, `V1` baseline, `V2` constraints, `V3` seed | Migrations apply from empty DB |
| 3 · Booking core | Validation, resource selection, transaction, `409` mapping | Adjacent allowed; overlap rejected |
| 4 · Reads | Availability slots, service catalog, vehicle list | Slots reflect busy and cancelled rows |
| 5 · Security | Keycloak realm, resource server, scopes, roles, tenancy | `401`, `403`, `404` rules pass |
| 6 · Tests | Unit, integration, concurrency, security, contract suites | `./gradlew test` passes; JaCoCo exists |
| 7 · Documentation | OpenAPI, quickstart, ADRs, assumptions | Swagger UI shows PKCE flow |
| 8 · Hardening | Logs, metrics, error consistency, performance checks | Correlation IDs; no token logging |

## Which constraints govern the sequence? {#task-guard}

| Constraint | Why it matters |
| --- | --- |
| No booking logic before `V2` constraints | Database rejects overlaps from the first write |
| Security before endpoint tests | Tests then use realistic token claims |
| Availability revalidates on create | An advisory slot is never trusted |
| No external calls inside the transaction | Commit stays short and deterministic |

@callout id=phase-warning level=warning title="Ordering rule"
Do not mark a phase complete while its exit check fails. Fix the failure before starting the next phase.

## What must be true before implementation? {#verification}

- [ ] Constitution check recorded in `plan.md`.
- [ ] Spec has no unresolved clarifications.
- [ ] `tasks.md` generated with `/speckit-tasks` before coding.
- [ ] Feature branch `001-unified-service-scheduler` exists.
- [ ] Docker and Java 21 are available locally.
- [ ] Definition of done agreed: tests, migrations, OpenAPI and docs.
