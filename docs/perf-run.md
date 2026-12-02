# Performance test runbook (k6)

Black-box load tests for **correctness under concurrency** (FR-009, SC-006, FR-010c). Functional gate remains `.\gradlew test` (`ConcurrentBookingIT`, `BookingIdempotencyConcurrentIT`).

Design: [api-performance-test-plan.md](./api-performance-test-plan.md)

## Prerequisites

1. [k6](https://grafana.com/docs/k6/latest/set-up/install-k6/) on PATH.
2. PostgreSQL via Compose:

   ```bash
   docker compose up -d
   ```

3. API (from repo root). Compose maps Postgres to **host 5433** (not 5432):

   ```powershell
   $env:DB_URL = "jdbc:postgresql://localhost:5433/appointmentscheduler"
   $env:DB_USER = "appointmentscheduler"
   $env:DB_PASSWORD = "appointmentscheduler"
   # if :8080 busy:
   $env:SERVER_PORT = "8081"
   .\gradlew bootRun
   ```

4. For unrestricted k6 load (skip in-app 429):

   ```powershell
   $env:SCHEDULING_RATE_LIMIT_ENABLED = "false"
   ```

5. Health check:

   ```bash
   curl -s http://localhost:8080/actuator/health
   ```

Local app enables **in-app rate limits** (`scheduling.rate-limit-*`, 429) plus optional gateway limits ([gateway-rate-limit.md](./gateway-rate-limit.md)). Disable for unrestricted k6: `scheduling.rate-limit-enabled: false`.

## Perf prep (clean + fleet seed)

Before P2 / P4 / stress-max, wrappers run **`perf/sql/perf-prep.sql`** on Compose Postgres (after localhost `K6_BASE_URL` check):

1. **Clean** — demo-dealership `appointment` rows + all `booking_idempotency` keys.
2. **Seed** — **24** extra technicians and **24** extra bays (**26×26** with Flyway demo).

**Safety:** manual prep requires `PERF_PREP_ALLOW=1`. `run-p2.ps1` / `run-stress-max.ps1` pass `-Force` only after verifying `K6_BASE_URL` is localhost.

```powershell
$env:PERF_PREP_ALLOW = "1"
.\perf\scripts\Invoke-PerfPrep.ps1
# Bash: PERF_PREP_ALLOW=1 ./perf/scripts/perf-prep.sh
```

Skip when debugging: `.\perf\scripts\run-p2.ps1 -SkipPrep` (stress-max: overlap only, not fleet capacity).

**Overlap audit** must use the same turnover as the API: `PERF_TURNOVER_MINUTES` (default `0`) passed to `overlap-audit-exit.sql`.

## Environment variables

| Variable | Default | Purpose |
|----------|---------|---------|
| `K6_BASE_URL` | `http://localhost:8080` | API origin |
| `K6_P2_VUS` | `30` | P2 parallel attempts (do not set `K6_VUS` — k6 v2 overrides scenarios) |
| `K6_VUS` | — | Avoid; breaks P2/stress scenario executors |
| `RUN_ID` | timestamp | Unique slot times and idempotency keys |
| `PERF_TURNOVER_MINUTES` | `0` | Must match `scheduling.turnover-minutes` for overlap audit |
| `PERF_PREP_ALLOW` | _(required for manual prep)_ | Acknowledges destructive SQL |
| `K6_STRESS_HOLD` | `90s` | stress-max ramp hold (do not use `K6_DURATION` — k6 v2 overrides scenarios) |
| `K6_DURATION` | — | Avoid; breaks scripted executors |

## Docker — fixed CPU/RAM + max load

Reproducible container limits (default **2 CPU**, **2 GiB RAM**, API on host **8085**):

**Full WM-A/B/C + CPU/RAM monitor:**

```powershell
.\perf\scripts\run-perf-docker-full.ps1
# → perf/reports/index-perf-<stamp>.html (all metrics + integrity + iframes)
```

```powershell
.\perf\scripts\run-docker-perf.ps1
# Tune:
$env:PERF_CPU_LIMIT="4.0"; $env:PERF_MEM_LIMIT="4g"; $env:PERF_API_HOST_PORT="8085"
.\perf\scripts\run-docker-perf.ps1 -ExtraPairs 64 -MaxVus 200 -StressHold 5m
```

Manual stack:

```powershell
.\gradlew -p backend bootJar
docker compose up -d postgres
docker compose --profile perf up -d --build app-perf
$env:K6_BASE_URL="http://localhost:8085"
.\perf\scripts\Invoke-PerfPrep.ps1 -Force -ExtraPairs 64
.\perf\scripts\run-perf-report.ps1
```

`application-perf` profile disables rate limits and raises Hikari pool. **64** extra tech/bay pairs (66 total) avoids `RESOURCE_UNAVAILABLE` during sustained auto-assign.

Report: `perf/reports/index-docker.html`

### Real traffic + CPU/RAM (recommended for submission)

Shop-shaped load: **25** concurrent users, **5m** plateau, ~70/25/5 read/book/check mix. P2/P4 gates + Docker stats CSV/chart.

```powershell
.\perf\scripts\run-real-traffic-perf.ps1 -SkipBuild
# tune:
.\perf\scripts\run-real-traffic-perf.ps1 -RealVus 20 -RealHold 5m -ExtraPairs 64
```

→ `perf/reports/index.html`, `<stamp>-docker-stats.html`, fziviello k6 HTML per scenario.

## k6 HTML reports

Per-scenario HTML uses vendored **[k6-report-html](https://github.com/fziviello/k6-report-html)** (`perf/k6/lib/k6-report-html/reportHtml.min.js`) via `handleSummary` in each scenario. Open `perf/reports/<stamp>-p2-hot-slot.html` in a browser (Bootstrap tabs: HTTP metrics, checks, groups).

Master index (iframes + SQL audit): `Write-PerfMasterHtml.ps1` → `perf/reports/index.html`.

## Full suite + HTML report

**P2 + P4 + stress-max** (matrix: [perf-test-matrix.md](./perf-test-matrix.md)):

```powershell
$env:K6_BASE_URL = "http://localhost:8082"
$env:SCHEDULING_RATE_LIMIT_ENABLED = "false"
.\perf\scripts\run-perf-suite.ps1 -ExtraPairs 64 -MaxVus 150
# → perf/reports/index.html + <stamp>-summary.md
```

Legacy (P2 + stress only):

```powershell
.\perf\scripts\run-perf-report.ps1
```

## P2 — hot-slot storm (required)

**Pass:** exactly **1× 201**, **(VUS−1)× 409** with `BOOKING_CONFLICT`; overlap audit **0 rows**.

```powershell
# Windows (k6 + SQL audit)
.\perf\scripts\run-p2.ps1
```

```bash
# Bash
./perf/scripts/run-p2.sh
```

Manual:

```bash
k6 run perf/k6/scenarios/p2-hot-slot.js
docker compose exec -T postgres psql -U appointmentscheduler -d appointmentscheduler < perf/sql/overlap-audit-exit.sql
```

Human-readable overlap listing (no auto-fail):

```bash
docker compose exec -T postgres psql -U appointmentscheduler -d appointmentscheduler -f perf/sql/overlap-audit.sql
```

## P4 — idempotency storm (required)

**Pass:** all responses **201**; JSON `id` identical across parallel POSTs; at most one new row.

```powershell
.\perf\scripts\run-p4.ps1
```

```bash
k6 run perf/k6/scenarios/p4-idempotency.js
```

## Real traffic — WM-A business load (P5)

Script: `perf/k6/scenarios/real-traffic.js`. Thresholds: book p95 &lt; 3s, read p95 &lt; 800 ms, mix ≥ 99%.

```powershell
$env:K6_BASE_URL = "http://localhost:8085"
k6 run -e K6_REAL_MAX_VUS=25 -e K6_REAL_HOLD=5m perf/k6/scenarios/real-traffic.js
```

## Stress max — optional high-VU soak

Simulates **WM-A integrator mix** (~70% GET range, ~25% POST auto-assign on **unique** slots, ~5% check→book) with server **random auto-assign** so load spreads across tech/bay pairs. Light shared-slot POSTs produce some **409**s without a pinned explicit pair.

Defaults: ramp to `K6_MAX_VUS` (default **150** in `config.js`), hold via `K6_STRESS_HOLD` (default **90s**).

```powershell
.\perf\scripts\run-stress-max.ps1
# optional higher VUs (not business baseline):
$env:K6_MAX_VUS = "150"; .\perf\scripts\run-stress-max.ps1
```

```bash
K6_MAX_VUS=100 K6_PEAK_RPS=50 k6 run perf/k6/scenarios/stress-max-local.js
```

**Read the stdout block** (`booking_409` count; mostly `RESOURCE_UNAVAILABLE` under fleet pressure). Overlap audit is the FR-009 gate (`PERF_TURNOVER_MINUTES` aligned with API). `realistic_mix_ok` counts `BOOKING_CONFLICT` and `RESOURCE_UNAVAILABLE` as acceptable. k6 writes `perf/reports/*`.

Script: [stress-max-local.js](../perf/k6/scenarios/stress-max-local.js)

## P1 / P3 — optional soak

After P2 and P4 are green:

```bash
k6 run perf/k6/scenarios/p1-availability.js
k6 run perf/k6/scenarios/p3-steady-book.js
docker compose exec -T postgres psql -U appointmentscheduler -d appointmentscheduler < perf/sql/overlap-audit-exit.sql
```

## Pass / fail

| Check | Hard? |
|-------|-------|
| P2: `booking_201` count = 1, `booking_409` = VUS−1 | Yes |
| P2: overlap audit | Yes |
| P4: all 201, single `id` | Yes |
| HTTP 5xx rate | Yes (&lt; 0.1% in plan) |
| p95 latency | Soft — record in [performance-results-snippet.md](./performance-results-snippet.md) |

k6 exits non-zero when thresholds fail.

## Data hygiene

Scripts use **2035+ UTC** slots derived from `RUN_ID`. Re-run safely; old rows remain unless you reset the DB (`docker compose down -v`).

## CI

PR pipeline runs Gradle tests only. Optional **smoke** workflow: `.github/workflows/perf.yml` (`workflow_dispatch`, non-blocking) — P2/P4 on empty CI Postgres at `K6_VUS=20`, no perf prep, no stress-max, no rate-limit disable. Not equivalent to local WM-A stress.

## Troubleshooting

| Symptom | Action |
|---------|--------|
| setup throws "API not healthy" | Wait for bootRun; check Compose Postgres |
| P2 more than one 201 | Stop; run overlap audit; file bug — do not weaken `*IT` |
| P4 mixed status codes | Confirm `Idempotency-Key` header; check app logs |
| k6 not found | Install k6; reopen shell |
| High book p95 under WM-A | Expected with large fleet catalog in `ResourcePairResolver`; tune VUs or document in snippet |