# E2E tests (business journeys)

Flow catalog: **[../docs/e2e-user-flows.md](../docs/e2e-user-flows.md)**  
Core req matrix: **[../docs/e2e-core-requirements-traceability.md](../docs/e2e-core-requirements-traceability.md)**  
Runbook: **[../docs/e2e-run.md](../docs/e2e-run.md)**

## Layout

```text
e2e/
  playwright.config.ts
  global-setup.ts
  api/           # J1–J15 black-box HTTP (see user-flow ids in catalog)
  ui/            # U1–U4 Playwright browser (U2–U4 need Keycloak)
  support/       # demo UUIDs, api client, ROPC tokens, ui-keycloak login helper
```

## Quick start

```bash
docker compose up -d && gradlew bootRun
cd e2e && npm ci && npm run test:api
```

See [docs/e2e-run.md](../docs/e2e-run.md) for Keycloak and UI commands.