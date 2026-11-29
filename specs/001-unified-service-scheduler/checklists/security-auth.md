# Security & Auth Requirements Quality Checklist

**Purpose**: Validate requirements for optional JWT, customer binding, anonymous access, and operational exposure—not penetration testing.

**Created**: 2026-11-29

**Feature**: [spec.md](../spec.md) · [plan.md](../plan.md) · [research.md](../research.md)

**Review Ownership**: Reviewer-owned requirements-quality artifact.

## Requirement Completeness

- [ ] CHK001 - Are anonymous access requirements explicit for all baseline booking/availability routes? [Completeness, Spec FR-011a]
- [ ] CHK002 - Is invalid/expired JWT behavior (401) specified separately from business validation errors? [Completeness, Spec US1 scenario 13, FR-011a]
- [ ] CHK003 - Is customer resolution from token documented with mismatch rejection cases? [Completeness, Spec FR-006a, US1 scenarios 11–12]
- [ ] CHK004 - Are optional `customerId` body field rules complete vs vehicle owner? [Completeness, FR-006a, FR-006b]
- [ ] CHK005 - Is P-2 JWT claim mapping (`customer_id`, `sub` fallback) written as a requirement or SDD assumption? [Completeness, Decisions Resolved P-2, plan]
- [ ] CHK006 - Are US4 OAuth hardening stories explicitly excluded from baseline mandatory auth requirements? [Completeness, Spec US4 vs FR-011a]

## Requirement Clarity

- [ ] CHK007 - Is “optional Bearer” defined as same endpoints for anonymous and authenticated without route duplication? [Clarity, Spec Clarifications Grill]
- [ ] CHK008 - Is UUID string format for `customer_id` claim consistent across plan, data-model, and openapi? [Clarity, plan P-2, data-model.md]
- [ ] CHK009 - Is Keycloak’s role limited to reference/demo vs CI (`mockJwt`) documented in requirements? [Clarity, plan grill, research.md]
- [ ] CHK010 - Is actuator public exposure bounded (health/readiness only) as a requirement? [Clarity, plan grill Security & ops]

## Requirement Consistency

- [ ] CHK011 - Do FR-006a token rules align with FR-011a without requiring auth for anonymous path? [Consistency, Spec]
- [ ] CHK012 - Does constitution optional-JWT baseline match spec mandatory FR-011a? [Consistency, constitution.md, Spec]
- [ ] CHK013 - Are deferred gateway rate limits not conflated with application security requirements? [Consistency, Spec Nice to Have]

## Acceptance Criteria Quality

- [ ] CHK014 - Can US1 scenarios 10–13 be validated from written auth requirements alone? [Measurability, US1]
- [ ] CHK015 - Are 403 scope failures reserved for US4 (deferred) vs baseline 401/400? [Measurability, US4 vs baseline]

## Scenario Coverage

- [ ] CHK016 - Are alternate flows (anonymous book, JWT book, invalid token) all specified? [Coverage, quickstart scenario 5]
- [ ] CHK017 - Is threat of booking as wrong customer addressed by token/customerId match rules? [Coverage, FR-006a]

## Non-Functional / Dependencies

- [ ] CHK018 - Is JWKS / resource-server configuration documented as SDD assumption not Keyloop mandate? [Assumption, Spec Reference implementation targets]

## Notes

- Baseline excludes mandated OAuth scopes, PKCE polish, and manager RBAC (US5)