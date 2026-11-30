# API gateway rate limiting (reference)

Rate limits are **not** enforced inside the Spring Boot app (assessment scope). Place them at the reverse proxy or API gateway.

## Suggested limits (per client IP)

| Route | Limit | Rationale |
|-------|-------|-----------|
| `POST /api/v1/appointments` | 30/min | Write path; concurrency already serialized in DB |
| `GET .../availability` | 120/min | Read-heavy; still bounded |
| `GET .../availability/check` | 120/min | Same |
| `POST .../cancel`, `.../reschedule` | 30/min | Lifecycle writes |

## nginx example (sketch)

```nginx
limit_req_zone $binary_remote_addr zone=book:10m rate=30r/m;
location /api/v1/appointments {
    limit_req zone=book burst=5 nodelay;
    proxy_pass http://scheduler-app:8080;
}
```

Return **429** with `Retry-After` when exceeded.

## Observability

Log `429` at gateway; correlate with `booking.conflicts` in app to distinguish rate limit vs real slot contention.