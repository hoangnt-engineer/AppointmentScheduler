# New chat handoff — AppointmentScheduler

Paste **one block** below into a fresh Cursor chat. Pick **A** (land monorepo), **B** (E2E), **C** (perf), or **D** (all in order).

**Repo**: `D:\AppointmentScheduler` · **Remote**: `origin/main` at **`a612b86`** (deep-review hardening committed).

---

## Local state (important)

Large **uncommitted** work may still be on disk:

| Area | Status |
|------|--------|
| Monorepo | `backend/`, `frontend/`, `authorization-server/`; root `gradlew` → `backend/` |
| Demo UI | `frontend/` Vite scaffold (book, list, PKCE) |
| Docs | `docs/e2e-user-flows.md`, `docs/api-performance-test-plan.md`, handoffs |
| Tests | `backend/` — run `.\gradlew test` from root (123 tests expected) |
| Not committed | monorepo move, auth-server folder, e2e/perf docs, frontend |

If git is dirty, complete **Prompt A** before E2E/perf or rebase mentally on committed `main`.

---

## Prompt A — Commit monorepo restructure

```text
Repo: D:\AppointmentScheduler

Land the monorepo split and auth-server separation. Uncommitted changes include:
- backend/ (Gradle + src moved from root)
- frontend/ (Vite demo UI)
- authorization-server/ (Keycloak realm + compose)
- Root gradlew wrappers, docker-compose paths, CI working-directory: backend
- DemoCorsConfig, RepoLayout test helper
- README, tasks.md, docs updates

Tasks:
1. git status — review all paths; exclude .specify/quality-loop/SEQ-025-* unless asked
2. Run .\gradlew test and .\gradlew actuatorPublicOnly from repo root — must pass
3. Single or split commits per .cursor/rules/commit-conventions.md (e.g. chore: monorepo layout, feat: demo frontend)
4. Do NOT push unless I say /commit-push with push
5. Fix README password-grant vs Keycloak PKCE-only if inconsistent

Deliver: commit hash(es), summary of layout for reviewers.
```

---

## Prompt B — Implement business E2E

```text
Repo: D:\AppointmentScheduler

Implement flow-based E2E (NOT duplicate backend *IT).

READ:
- docs/e2e-user-flows.md (J1–J9 API, U1–U3 UI)
- e2e/README.md
- docs/e2e-new-chat-handoff.md (full requirements)

Implement under e2e/ only. Journey file names: j1-guest-book, j3-availability-race, etc.
Tier 1 J1–J6: black-box HTTP vs localhost:8080 (compose + bootRun or test harness).
Tier 2 J7–J9: cancel/reschedule/list.
Tier 3 U1–U3: Playwright + frontend/ + optional Keycloak profile.

Demo UUIDs from README; slot times 2035+ UTC; unique Idempotency-Key per run.
Add docs/e2e-run.md; optional CI job (non-blocking until green).

Verify: npm run test:e2e (or documented equivalent). Keep .\gradlew test green.

Start: J1 → J3 → J5 → J7 → U1.
```

---

## Prompt C — Implement API performance tests (core requirements)

```text
Repo: D:\AppointmentScheduler

Implement k6 load tests per docs/api-performance-test-plan.md.

Focus: correctness under load (FR-009, SC-006), not latency vanity.
- P2 hot-slot storm: 1×201, rest 409, overlap-audit.sql = 0 rows
- P4 idempotency parallel same key
- P1/P3 soak optional after P2/P4 green

Add perf/k6/, perf/sql/overlap-audit.sql, docs/perf-run.md.
Target: API at http://localhost:8080 after docker compose up + gradlew bootRun.
Nightly CI optional; PR keeps gradlew test only.

Do not weaken integration tests. Document first run p95 in a short results snippet.
```

---

## Prompt D — Full stack (recommended order)

```text
Repo: D:\AppointmentScheduler

Execute in order:
1. Prompt A — commit monorepo (if git still dirty); verify gradlew test
2. Prompt B — E2E J1–J6 + e2e-run.md
3. Prompt C — k6 P2 + P4 + overlap audit

Follow docs in docs/NEW_CHAT_HANDOFF.md for paths and constraints.
Ask before push. Conventional commits; scope no-task or explicit task if added to tasks.md.
```

---

## Quick reference

| Path | Role |
|------|------|
| `backend/` | Spring resource server API |
| `authorization-server/` | Keycloak OIDC |
| `frontend/` | Vite demo UI (:5173) |
| `e2e/` | Planned journey tests |
| `perf/` | Planned k6 (see plan doc) |
| `specs/001-unified-service-scheduler/` | Spec, quickstart, tasks |

```bash
docker compose up -d
docker compose --profile keycloak up -d   # optional JWT
.\gradlew bootRun
cd frontend && npm install && npm run dev
```

---

## Done already (no redo unless broken)

- Keyloop tasks T001–T120 marked complete in tasks.md
- Deep-review hardening commit `a612b86` on main
- 123× `*IT` + unit tests (MockMvc + Testcontainers)

---

## Optional follow-ups (lower priority)

- README Keycloak login via UI not password grant
- `scheduling.enforce-customer-scoped-access` prod note
- Regen tasks-board.html (T085)
- Video outline / reviewer walkthrough