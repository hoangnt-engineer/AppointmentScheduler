# Performance results snippet (local baseline)

Record after first green run on **Compose + bootRun** (2 vCPU class machine). Informational only — not a release gate.

**Date:** 2026-12-01  
**Host:** Windows local — API `:8082`, Postgres docker `:5433`, `SCHEDULING_RATE_LIMIT_ENABLED=false`  
**k6:** `C:\Program Files\k6\k6.exe`  
**Git:** main @ 7d6525e  
**Reports:** `perf/reports/*` (gitignored JSON/HTML)

## 2026-12-01 — top local load (P2 + stress-max)

| Run | Result |
|-----|--------|
| **P2** `K6_VUS=100`, same tech+bay + start | **PASS** — **1×201**, **99×409**, POST p95 **676 ms** |
| **Overlap audit** (turnover 0) | **0 rows** |
| **stress-max** ~100 VUs × **90s** (~82.8k iters) | **PASS** after `isAcceptableBookRejection` (overlap audit clean) |
| stress-max (metrics) | **212** book 201, **20 580** book 409, **57 929** range 200; book/read p95 **~183 ms** |

**409 semantics:** P2 losers must be `BOOKING_CONFLICT`. WM-A stress treats `BOOKING_CONFLICT` and `RESOURCE_UNAVAILABLE` as acceptable book rejections in `realistic_mix_ok` (`perf/k6/lib/checks.js`). Overlap audit remains the hard FR-009 gate.

**Perf:** hot-slot races are fast (~0.7s for 100 parallel POSTs). Sustained mix at 100 VUs pushes book/read p95 to ~180ms (Tomcat + Postgres + row locks + auto-assign catalog).

**Capacity:** Run with `PERF_PREP_ALLOW=1` (or `run-*-ps1 -Force` via wrappers) before stress-max to seed **26×26** fleet — `-SkipPrep` only for overlap/debug, not fleet sizing claims.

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
$env:PERF_PREP_ALLOW = "1"
$env:DB_URL="jdbc:postgresql://localhost:5433/appointmentscheduler"
$env:SERVER_PORT="8081"
$env:SCHEDULING_RATE_LIMIT_ENABLED="false"
.\gradlew bootRun
.\perf\scripts\run-stress-max.ps1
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