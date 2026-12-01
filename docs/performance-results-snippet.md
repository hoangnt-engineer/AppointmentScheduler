# Performance results snippet (local baseline)

Record after first green run on **Compose + bootRun** (2 vCPU class machine). Informational only — not a release gate.

**Date:** 2026-12-01  
**Host:** Windows local — API `:8081`, Postgres docker `:5433`  
**`K6_VUS` / `K6_PEAK_RPS`:** 100 / 50  
**Git:** _(current working tree)_

## Stress-max-local (`stress-demo-3`)

~**10.9k** HTTP requests in **2m15s**: **50 POST/s** on one hot slot (tech1+bay1) + **50 GET/s** availability range.

| Signal | Measured | Meaning |
|--------|----------|---------|
| **201** | **1** | Single winner — FR-009 holds under load |
| **409 `BOOKING_CONFLICT`** | **4673** | Losers rejected; no double-book |
| **5xx** | **0** | No pool collapse at this load |
| POST winner p95 | **32 ms** | One successful lock+insert |
| POST loser p95 | **15.7 ms** | Fast conflict after lock race |
| GET range p95 | **13.8 ms** | Read path while writes contend |
| Overlap audit | **0 rows** | No overlapping CONFIRMED appointments |

**Bottleneck (design, not bug):** same-slot POSTs serialize on `FOR UPDATE` (technician + bay). Default **Hikari ~10** connections caps concurrent transactions; at **50 RPS** most requests queue or lose the race quickly with **409**.

Reproduce:

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5433/appointmentscheduler"
$env:SERVER_PORT="8081"
.\gradlew bootRun
.\perf\scripts\run-stress-max.ps1
# or harder:
$env:K6_PEAK_RPS="80"; .\perf\scripts\run-stress-max.ps1
```

## P2 / P4 gate runs (pending dedicated snippet)

| Scenario | p95 `http_req_duration` | Notes |
|----------|-------------------------|-------|
| P2 hot-slot | _run `run-p2.ps1`_ | expect 1×201, 29×409 @ VUS=30 |
| P4 idempotency | _run `run-p4.ps1`_ | 30×201, one `id` |

## Plan reference targets (§5 api-performance-test-plan)

| Endpoint class | Suggested p95 (local) |
|----------------|-------------------------|
| GET check | &lt; 200 ms |
| GET range 7d | &lt; 500 ms |
| POST book (no contention) | &lt; 300 ms |
| POST book (contention) | &lt; 2 s or fast 409 |