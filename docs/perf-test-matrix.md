# Performance test matrix (k6)

**Purpose:** correctness under load (FR-009, SC-006, FR-010c), not release latency gate.  
**Plan:** [api-performance-test-plan.md](./api-performance-test-plan.md) · **Run:** [perf-run.md](./perf-run.md)

## Strategy layers

| Layer | Tool | When |
|-------|------|------|
| Functional concurrency | `.\gradlew test` (`ConcurrentBookingIT`, idempotency ITs) | Every commit |
| Black-box perf gate | k6 P2 + P4 + overlap SQL | Before demo / after booking changes |
| WM-A **real traffic** (business) | `real-traffic.js` + `run-real-traffic-perf.ps1` | 25 VUs, 5m hold, CPU/RAM via Docker stats |
| WM-A stress (optional) | `stress-max-local.js` | High VU soak only when tuning limits |

## Scenario → script (implemented)

| ID | Workload | Script | Wrapper | Hard pass criteria |
|----|----------|--------|---------|-------------------|
| **P2** | WM-B hot-slot | `perf/k6/scenarios/p2-hot-slot.js` | `run-p2.ps1` | 1×201, (N−1)×409 `BOOKING_CONFLICT`; overlap 0 |
| **P4** | WM-C idempotency | `perf/k6/scenarios/p4-idempotency.js` | `run-p4.ps1` | All 201; one appointment `id` |
| **P5** | Real traffic | `real-traffic.js` | `run-real-traffic-perf.ps1` | mix ≥99%; book/read p95 thresholds; overlap 0 |
| **P5b** | Stress (optional) | `stress-max-local.js` | `run-stress-max.ps1` | overlap 0 |
| **P1** | Read soak | `p1-availability.js` | manual | Optional |
| **P3** | Steady POST | `p3-steady-book.js` | manual | Optional |
## Full suite (correctness)

```powershell
docker compose up -d postgres
# API: bootRun :8082 OR docker --profile perf → :8085
$env:K6_BASE_URL = "http://localhost:8085"
$env:SCHEDULING_RATE_LIMIT_ENABLED = "false"   # if not using application-perf
.\perf\scripts\run-perf-suite.ps1 -ExtraPairs 64 -MaxVus 150
# → perf/reports/index.html + <stamp>-summary.md
```

**Recommended business load + CPU/RAM:** `.\perf\scripts\run-real-traffic-perf.ps1` → `perf/reports/index.html`

Legacy: `run-docker-perf.ps1` (P2 + stress only).

## Data prep

`Invoke-PerfPrep.ps1 -Force -ExtraPairs <1..96>` — wipes demo appointments + idempotency; seeds fleet.  
**250** extra pairs (252 total) default for WM-A — cuts `RESOURCE_UNAVAILABLE`; **26** enough for P2/P4 only. Max **500** via `Invoke-PerfPrep -ExtraPairs`.

## Reports

| Artifact | Path |
|----------|------|
| HTML index | `perf/reports/index.html` |
| Per-scenario | `perf/reports/<stamp>-{p2,p4,stress}-*.html` |
| Summary md | `perf/reports/<stamp>-summary.md` |
| Baseline narrative | [performance-results-snippet.md](./performance-results-snippet.md) |