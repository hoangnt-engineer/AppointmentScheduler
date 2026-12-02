# OIDC login with PKCE

**HTML guide (reviewers):** [submission/oidc-pkce-login.html](./submission/oidc-pkce-login.html)

| Way to sign in | Use when |
|----------------|----------|
| **Demo UI** (:5173) → Sign in | Browser demo, U2, video |
| **Swagger UI** → Authorize → oauth2Pkce | Try API with token |
| **Password grant** (cURL) | Local scripts only — [README](../README.md) |

Stack: `docker compose --profile keycloak up -d` · API with `SPRING_PROFILES_ACTIVE=keycloak` · realm `appointment-scheduler`.

Implementation: `frontend/src/auth.js` (authorization code + PKCE S256, `state`, `nonce`, OIDC logout),
`application-keycloak.yml` (Swagger PKCE), `OpenApiConfig` oauth2Pkce scheme, realm `pkce.code.challenge.required`.