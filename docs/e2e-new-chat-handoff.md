# Handoff: implement E2E from user flows (paste into new chat)

Use this in a **fresh Cursor chat** so the agent implements E2E without inheriting old context.

---

## Copy-paste prompt (start here)

```text
Implement business-flow E2E for D:\AppointmentScheduler.

READ FIRST:
- docs/e2e-user-flows.md (journey catalog J1–J9, U1–U3)
- e2e/README.md (target layout)
- specs/001-unified-service-scheduler/user-flows-and-edge-cases.md (flow IDs F0–F5)

REQUIREMENTS:
1. Tests live under e2e/ only — do NOT reorganize or duplicate backend *IT.java.
2. Name tests by journey (j1-guest-book, j7-cancel-frees-slot), NOT by codebase packages.
3. Tier 1 (J1–J6) must run in CI; implement as API black-box against http://localhost:8080
   (SpringBootTest RANDOM_PORT + @DynamicPropertySource, OR docker compose + health wait).
4. Tier 2 (J7–J9) same style; wire into CI or nightly job.
5. Tier 3 (U1–U3): Playwright against frontend/; document manual prereqs (Keycloak profile).
6. Use demo UUIDs from README; future slot times (2035+) per journey; unique Idempotency-Key per run.
7. Add npm scripts in e2e/package.json; optional root script or CI job (do not break existing gradlew test).
8. Update docs/e2e-user-flows.md if journey steps change; keep quickstart traceability.

DELIVERABLES:
- e2e/package.json, playwright.config.ts (if UI), api/*.spec.ts for J1–J6 minimum
- global-setup health check for API (+ Keycloak for J4 subset)
- Short docs/e2e-run.md with commands
- Prove: npm run test:e2e (or documented compose + test) green locally

CONSTRAINTS:
- Monorepo: backend/, authorization-server/, frontend/
- gradlew from repo root delegates to backend/
- No secrets in repo; use demo Keycloak user demo-alex/demo only in docs

Start with J1, J3, J5, then J7; then U1 if time permits.
```

---

## What already exists (do not confuse with E2E)

- **123 Gradle tests** — in-process MockMvc + Testcontainers Postgres (`backend/src/test/**/**/*IT.java`).
- **No** Playwright, **no** black-box HTTP suite, **no** Keycloak in CI tests today.

---

## Suggested CI sketch (agent may implement)

```yaml
# .github/workflows/e2e.yml (optional second job)
- docker compose up -d
- ./gradlew bootRun & wait-on http://localhost:8080/actuator/health
- cd e2e && npm ci && npm run test:api
```

---

## Review checklist

- [ ] Every spec file title matches a row in `docs/e2e-user-flows.md`
- [ ] Failure output shows journey step (step 3: book slot S)
- [ ] J1–J6 pass without frontend build
- [ ] README links to `docs/e2e-run.md`