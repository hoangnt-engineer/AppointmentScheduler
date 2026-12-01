# E2E traceability — Keyloop core requirements

Source: [spec.md](../specs/001-unified-service-scheduler/spec.md) Scenario A (requirements 1–3) and [user-flows-and-edge-cases.md](../specs/001-unified-service-scheduler/user-flows-and-edge-cases.md).

| Core requirement | E2E specs (black-box) | Typical edge / conflict |
|------------------|----------------------|-------------------------|
| **1. Resource constrained booking** | J1, J2, J15, `cr1-resource-constrained-booking.spec.ts` | Partial pair, bad refs, skill/bay rules, explicit conflict |
| **2. Real-time availability check** | J1, J3, J6, J7, `cr2-real-time-availability.spec.ts` | Range shape, duration, invalid range, skill-gated check, post-cancel |
| **3. Confirmed appointment record** | J1, J12, `cr3-confirmed-appointment-record.spec.ts` | Full body fields, GET parity, diesel skill assignment |
| **Lifecycle / concurrency** | J3, J5, J7, J8, J13, `cr-conflicts-lifecycle.spec.ts` | Stale book, idempotency, cancel/reschedule edges, adjacent slots |

Gradle `*IT` remains the exhaustive matrix; E2E exercises **journey-shaped** coverage over HTTP.

## User Story 1 → E2E

| US1 scenario | E2E |
|--------------|-----|
| 1 Happy confirm | J1, CR3 |
| 2 No free pair | CR1 explicit conflict |
| 3 Concurrent / stale | J3, J2 |
| 4 Inconsistent refs | CR1 wrong dealership / unknown vehicle |
| 5 Auto-assign tie-break | CR3 lowest tech when explicit omitted |
| 6 Explicit pair | J15, CR1 |
| 7 Partial tech/bay | J2, CR1 |
| 8 Skill missing | CR1, CR2 |
| Adjacent slots (F2-14) | CR conflicts |

Run API suite: `cd e2e && npm run test:api` (see [e2e-run.md](./e2e-run.md)).