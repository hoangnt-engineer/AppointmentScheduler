# Requirements traceability

**Final package:** [submission/final-submission.html](./submission/final-submission.html)

**Reviewer HTML (printable):** [submission/requirements-traceability.html](./submission/requirements-traceability.html)

Normative source: [specs/001-unified-service-scheduler/spec.md](../specs/001-unified-service-scheduler/spec.md).

| Document | Purpose |
|----------|---------|
| [requirements-traceability.html](./submission/requirements-traceability.html) | Full FR / SC / deliverable → code, tests, SDD |
| [e2e-core-requirements-traceability.md](./e2e-core-requirements-traceability.md) | Scenario A requirements 1–3 ↔ E2E specs |
| [user-flows-and-task-traceability.md](../specs/001-unified-service-scheduler/user-flows-and-task-traceability.md) | Journeys ↔ Gradle tasks |
| [technical-reference.html](./submission/technical-reference.html) | Database, API logic, flows |

**Scenario A core (brief):**

1. Resource constrained booking → `POST /api/v1/appointments`, `BookAppointmentService`, J1/CR1.
2. Real-time availability → `GET …/availability`, `GET …/availability/check`, J1/J3/CR2.
3. Confirmed record → `appointment` table, 201 response, J12/CR3.

**Verify:** `./gradlew test` (integration), `cd e2e && npm run test:api` (journeys).