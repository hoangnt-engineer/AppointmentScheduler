# Architecture viewer

**Current interactive diagrams** (open in a browser):

| Viewer | Path |
|--------|------|
| **Hub (recommended)** | [`index.html`](index.html) — tabs: system map, backend context, PKCE login |
| Backend context (SDD §2.1) | [`backend-context-map.html`](backend-context-map.html) — guest vs JWT paths, click-through notes |
| System map only | [`system-map.html`](system-map.html) |
| Login / PKCE detail | [`demo-login-sequence.html`](demo-login-sequence.html) |

From repository root, open:

```text
docs/architecture/index.html
```

Or serve the repo with any static server and browse to `/docs/architecture/`.

## What the diagrams show

1. **System map** — Monorepo layout: `backend/`, `authorization-server/`, `frontend/`, `e2e/`, Postgres, optional Keycloak, CI and specs. Matches the [README](../../README.md) layout table.
2. **Backend context** — Hexagonal Spring stack: animated **guest book** vs **JWT lifecycle** traffic, inspector panel per component (`AppointmentCallerPolicy`, Flyway V6, etc.).
3. **Login sequence** — Demo UI sign-in (PKCE), welcome flow, JWT-backed book/list/cancel against the resource server.

Written design detail remains in [system-design.md](../system-design.md) (domain, concurrency, layering).

## Regenerate diagrams (Archify)

Candidates live in this folder. From repo root (requires [Archify](https://github.com/tt-a1i/archify) skill or CLI):

```powershell
node path\to\archify\bin\archify.mjs finalize architecture docs/architecture/candidate-system.json docs/architecture/system-map.html --quality showcase

node path\to\archify\bin\archify.mjs finalize sequence docs/architecture/candidate-login-sequence.json docs/architecture/demo-login-sequence.html --quality showcase
```

Historical exports also exist under `.archify/` (timestamped folders).

## Older diagram

Pre-monorepo map: `.archify/architecture-unified-service-scheduler-20261128-143700/` (OIDC was “nice to have” only). Use **system-map.html** here for the current split AS / API / frontend layout.