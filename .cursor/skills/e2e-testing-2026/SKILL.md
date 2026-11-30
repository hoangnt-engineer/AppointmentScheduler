---
name: e2e-testing-2026
description: Plan, write, and maintain end-to-end tests for critical user journeys—pyramid-to-diamond strategy, Playwright/Cypress automation, intent-based specs, CI on PRs, independence, flake control. Use when adding E2E tests, debugging flaky browser tests, designing test strategy, or when the user mentions E2E, Playwright, Cypress, or user-journey testing.
disable-model-invocation: true
---

# E2E Testing (2026)

E2E tests answer one question: **does the app work the way a user expects**, across browser, API, DB, and externals—not isolated units or single service boundaries.

## When to use this skill

- Choosing what to cover with E2E vs unit/integration
- Authoring or refactoring browser tests
- CI placement, flake triage, stable auth for tests
- Comparing hand-coded automation vs intent/structured specs

## Strategy: diamond, not skinny pyramid top

| Layer | Role |
|-------|------|
| Unit | Foundation; fast, isolated logic |
| Integration | Component/service boundaries |
| E2E | Critical journeys; broader than “as few as possible” when tooling is fast and maintainable |

Old rule “minimize E2E” weakens when runs are seconds-scale, locators self-heal or use resilient selectors, and agents can maintain specs in-repo.

**Default coverage target**: revenue and risk paths first—auth, checkout/payment, core data entry, account management—not every page. ~30–50 well-maintained journeys often beats hundreds of neglected scripts.

## Authoring approaches

**Hand-coded (Playwright primary OSS default; Cypress for dev-centric DX)**

- Prefer role/text/test-id locators over brittle CSS class chains
- One scenario per test; own setup and teardown; no shared mutable state across tests

**Intent-based (YAML or structured natural language in git)**

- Separate *what* is verified from *how* the DOM is wired; UI refactors should not rewrite goals
- Example shape (vendor-neutral):

```yaml
goal: Verify login and dashboard access
statements:
  - intent: Navigate to the login page
  - intent: Enter email address and password
  - intent: Click the Sign In button
  - VERIFY: the dashboard is visible with a welcome message
```

Self-healing pattern (when platform supports it): cache good locators, AI/heuristic fallback on miss, update cache on success—aim for deterministic replay in CI after cache warm.

**Agent-driven**: generate or update E2E from spec/PRD; human reviews structured spec before merge; same agent that built the feature maintains tests in-repo when that is team policy.

## Workflow checklist

```
- [ ] Map critical user journeys (business impact ladder)
- [ ] Add E2E only where lower layers cannot catch the failure (distributed flows, full-stack UX)
- [ ] Independent tests: seed data, run, cleanup (or isolated tenants/users)
- [ ] Run on every PR in CI—not nightly-only
- [ ] Capture evidence on failure: screenshot, trace, relevant network
- [ ] Track flake rate; quarantine chronic flakes; fix root cause (timing, shared state, env drift)
```

## Stable patterns

- **Auth**: dedicated test users, storage state fixtures, or API seeding—document pattern in project; avoid order-dependent login in every test unless required
- **Third parties**: stub or contract-test boundaries; E2E hits real sandboxes only where necessary
- **Data**: factories or APIs for setup; never depend on another test’s leftovers
- **Assertions**: user-visible outcomes (copy, navigation, persisted state via API check), not implementation details

## Anti-patterns

- E2E for every edge case already covered by fast unit tests
- Shared DB rows or “test 2 runs after test 1”
- Ignoring red CI because “it’s always flaky”
- Selectors tied to layout/CSS that designers change weekly

## Tooling snapshot (2026)

- **Automation**: Playwright (Chromium/Firefox/WebKit); Cypress where team already standardized
- **AI-native lifecycle**: intent specs, generation, self-healing—optional layer on top of in-repo tests and CI; not a substitute for journey selection and review

## Additional resources

- FAQ, takeaways, and source: [reference.md](reference.md) (Shiplight 2026 guide)