# Production hardening (beyond Keyloop Scenario A minimum)

Assessment **allows** anonymous booking for reviewer convenience. A senior backend delivery should **document** how this would run in a dealership integrator environment.

## Authentication

| Environment | Recommendation |
|-------------|----------------|
| **Assessment / demo** | Anonymous + optional JWT (`customer_id` claim) per FR-011a |
| **Production** | Require JWT or mTLS for `POST /appointments`; set `scheduling.enforce-customer-scoped-access: true` so GET/list/cancel/reschedule require JWT `customer_id`; keep read-only catalog public if needed |
| **Vehicle-scoped token** | Short-lived token bound to `vehicleId` after owner OTP — not implemented; SDD assumption for mobile apps |

**Cross-customer**: Cancel/read/reschedule use **403** when JWT customer ≠ appointment customer (pinned in spec).

## Rate limiting

Application stays thin; **429** at API gateway (see `docs/gateway-rate-limit.md` task T098). Suggested: 60 req/min/IP on `POST /appointments`, 120 on GET availability.

## Abuse scenarios

| Threat | Mitigation |
|--------|------------|
| Guess UUID book | Production auth; rate limits; no public vehicle enumeration |
| Idempotency key spam | 128-char max; purge job (T080) |
| Wide availability scrape | 31-day cap; short ranges in UX |
| Cached availability | **Avoid** caching bookable slots without invalidation — see SDD §7.1; POST must re-validate under lock (FR-010a) |

## Data retention

- Appointments retained (including `CANCELLED`) for audit.
- Idempotency rows **24h** TTL.

## Operability

- Readiness: DB + Flyway applied.
- Alerts on `booking.conflicts` spike (contention or abuse).

## Out of scope (explicit)

Shop-floor tablet UI, DMS sync, parts delay, no-show automation.