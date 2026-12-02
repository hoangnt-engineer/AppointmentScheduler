# Performance results snippet (local baseline)

Record after green **run-perf-suite** or **run-docker-perf**. Informational — not a release gate.  
Matrix: [perf-test-matrix.md](./perf-test-matrix.md)

---

## 2026-12-02 — Real traffic `20261202-081742` (business baseline — **latest**)

**Runner:** `run-real-traffic-perf.ps1` · **Git:** `40cdf5b` · **Fleet:** 66×66 · **Load:** **25 VUs**, **5m** hold · **Docker:** 2 CPU / 2 GiB · **HTML:** [k6-report-html](https://github.com/fziviello/k6-report-html)

| Scenario | Result |
|----------|--------|
| **P2** @ 100 VU | **PASS** — 1×201, 99×409; p95 **~249 ms** |
| **P4** | **PASS** — p95 **~48 ms** |
| **real-traffic** WM-A | **PASS** — 0% http fail; book/read p95 **~267 / ~246 ms**; 6566×201, 1113×409 |
| **Overlap audit** | **0 rows** |
| **Resources (peak)** | app **~205% CPU** (of 2 cores), **~993 MiB** (~48.5% of 2 GiB); Postgres **~21% CPU**, **~100 MiB** |

**Reports:** [`perf/reports/index.html`](../perf/reports/index.html) · [`20261202-081742-docker-stats.html`](../perf/reports/20261202-081742-docker-stats.html) · `20261202-081742-real-traffic.html`

Interpretation: at **shop-shaped** concurrency (not 150 VU stress), latency stays **sub-second p95** on read and book; CPU saturates ~2 cores under sustained mix — realistic for a small dealership API tier.

---

## 2026-12-02 — Docker suite `20261202-075355` (stress 90s, k6-report-html)

**Git:** `40cdf5b` · **API:** `http://localhost:8085` · **Fleet:** 252×252 · **HTML:** [fziviello/k6-report-html](https://github.com/fziviello/k6-report-html) via `perf/k6/lib/summary-export.js`

| Scenario | Result |
|----------|--------|
| **P2** @ 100 VU | **PASS** — 1×201, 99×409; p95 **~155 ms** |
| **P4** | **PASS** — p95 **~64 ms** |
| **stress-max** @ 150 VU, 90s | **PASS** — 422×201, 47×409, 0% http fail |
| **Overlap audit** | **0 rows** |

**Reports:** `perf/reports/20261202-075355-{p2,p4,stress-max}.html` · master [`index.html`](../perf/reports/index.html)

---

## 2026-12-02 — Docker suite `20261202-073027` (252-pair fleet)

**Git:** `40cdf5b` · **API:** `http://localhost:8085` (`app-perf`) · **Fleet:** **252×252** · **stress hold:** 90s (not 3m) · **Runner:** `run-perf-suite.ps1`

| Scenario | Result |
|----------|--------|
| **P2** WM-B @ 100 VU | **PASS** — 1×201, 99×409; p95 **~128 ms** |
| **P4** WM-C @ 100 parallel | **PASS** — p95 **~19 ms** |
| **stress-max** WM-A @ 150 VU, 90s | **PASS** — **448×201**, **46×409**, 0% http fail; book/read p95 **~15.3 s / ~14.3 s** |
| **Overlap audit** | **0 rows** |

**Master report:** [`perf/reports/index.html`](../perf/reports/index.html) · [`index-perf-20261202-073027.html`](../perf/reports/index-perf-20261202-073027.html)

---

## 2026-12-02 — Docker full suite `20261202-072346` (252-pair fleet, 3m stress)

**Git:** `40cdf5b` (local) · **Fleet:** **252×252** (`ExtraPairs=250`, `perf-prep.sql` pattern DELETE) · **Limits:** 2 CPU / 2 GiB · **Runner:** `run-perf-docker-full.ps1`

| Scenario | Result |
|----------|--------|
| **P2** WM-B @ 100 VU | **PASS** — 1×201, 99×409; p95 **~267 ms** |
| **P4** WM-C @ 100 parallel | **PASS** — p95 **~59 ms** |
| **stress-max** WM-A @ 150 VU, 3m | **PASS** — 621×201, **77×409** (was **121–173** at ~98 fleet), 0% http fail; book/read p95 **~19.3 s / ~18.0 s** |
| **Overlap audit** | **0 rows** |
| **Resources** | `app-perf` ~**990 MiB** / 2 GiB idle post-run (~48%); stats `20261202-072346-docker-stats.html` |

**Master report:** `perf/reports/index-perf-20261202-072346.html` · `index-docker-full.html`

---

## 2026-12-02 — Docker full suite `20261202-055446` (best practice)

**Git:** `40cdf5b` · **Fleet:** 98×98 · **Limits:** 2 CPU / 2 GiB · **Runner:** `run-perf-docker-full.ps1`

| Scenario | Result |
|----------|--------|
| **P2** WM-B @ 100 VU | **PASS** — 1×201, 99×409; p95 **~2006 ms** |
| **P4** WM-C @ 100 parallel | **PASS** — p95 **~118 ms**; single appointment id |
| **stress-max** WM-A @ 150 VU, 3m | **PASS** — 2604×201, 173×409, 0% http fail; book/read p95 **~3702 / 3385 ms** |
| **Overlap audit** | **0 rows** |
| **Resources** | `app-perf` ~**796 MiB** / 2 GiB peak (~39%); see `20261202-055446-docker-stats.html` |

**Master report:** `perf/reports/index-docker-full.html` (also copied to `index.html`)

---

## 2026-12-01 — Docker `app-perf` (2 CPU / 2 GiB, :8085)

**Git:** `8233b6f` · **Fleet:** 66 tech×bay (`ExtraPairs=64`) · **Reports:** `perf/reports/20261201-160538-*`, `index-docker.html`

| Scenario | Result |
|----------|--------|
| **P2** @ 100 VU | **PASS** — **1×201**, **99×409**; POST p95 **~1561 ms** |
| **stress-max** @ 150 VU, 3m hold | **PASS** — **4306** book 201, **167** book 409; **0%** http fail; book/read p95 **~2521 / ~2400 ms** |
| **Overlap audit** | **0 rows** (after P2 + stress) |

---

---

## 2026-12-01 — Local bootRun (:8082)

| Run | Result |
|-----|--------|
| **P2** `K6_VUS=100` | **PASS** — **1×201**, **99×409**, POST p95 **676 ms** |
| **stress-max** ~100 VU × 90s | **PASS** — overlap clean; book/read p95 **~183 ms** (26×26 fleet) |

---

## Pass criteria (hard)

| Check | Gate |
|-------|------|
| P2 | `booking_201` = 1, `booking_409` = VUs−1 |
| P4 | All **201**; single appointment `id` |
| P2 / stress | `overlap-audit-exit.sql` → **0 overlaps** |
| stress | `http_req_failed` &lt; 5%; `realistic_mix_ok` &gt; 95% |

**409 semantics:** P2 losers → `BOOKING_CONFLICT`. WM-A stress also accepts `RESOURCE_UNAVAILABLE` (`perf/k6/lib/checks.js`).

---

## Plan reference targets (§5 api-performance-test-plan)

| Endpoint class | Suggested p95 (local) |
|----------------|-------------------------|
| GET check | &lt; 200 ms |
| GET range 7d | &lt; 500 ms |
| POST book (no contention) | &lt; 300 ms |
| POST book (contention) | &lt; 2 s or fast 409 |

For **stress** (150 VU), see `20261202-073027` / `075355` — use **real-traffic** run above for submission narrative.