# API performance test plan — aligned to Scenario A core requirements

**Status**: Implemented — run via [perf-run.md](./perf-run.md) and `perf/k6/scenarios/`.  
**Normative behavior**: [spec.md](../specs/001-unified-service-scheduler/spec.md), [constitution](../.specify/memory/constitution.md) (**Correctness before throughput**).  
**Architecture context**: [system-design.md](./system-design.md) §3.1a, §7.

Performance testing here proves the **mandatory scheduling invariants still hold under load** and documents **capacity characteristics** — it does **not** replace `ConcurrentBookingIT` / SC-006 functional tests.

---

## 1. Goals

| Goal | Core requirement / spec |
|------|-------------------------|
| **G1** | Under concurrent **POST /appointments**, at most one **CONFIRMED** row per overlapping technician/bay (FR-009, SC-002, SC-006). |
| **G2** | **GET availability** (range + check) stays consistent with booking rules (FR-010, FR-010a) — no “performance mode” that skips policy. |
| **G3** | **409** `BOOKING_CONFLICT` and **503**/timeout behavior under lock contention remain predictable (SDD §7, `LockTimeoutIT`). |
| **G4** | **Idempotency** under parallel same-key POST: ≤1 appointment row; replays return stored **201** (FR-010c). |
| **G5** | Observe **p95/p99 latency** and **error mix** for README/SDD “consider scalability” — **document**, not Keyloop gate. |

### Non-goals

- UI / Playwright performance (see [e2e-user-flows.md](./e2e-user-flows.md)).
- Keycloak login load (authorization server is separate).
- Multi-region, read replicas, or cached availability (SDD §7.1 — out of scope unless explicitly added).
- Beating arbitrary latency SLOs without documented business assumption.

---

## 2. Core requirement → performance scenarios

| ID | User-visible intent | Primary API | Load pattern | Correctness oracle |
|----|---------------------|-------------|--------------|-------------------|
| **P1** | Many drivers check slots before booking | `GET .../availability`, `GET .../check` | Steady read RPS, 7-day ranges | Sample responses still pass policy (bookable slots bookable when probed) |
| **P2** | Hot slot contention (same tech/bay) | `POST /appointments` | N concurrent POSTs, **same** `startTime` | Exactly **1× 201**, **(N-1)× 409**; DB count = 1 for interval |
| **P3** | Steady booking day | `POST` auto-assign | Sustained moderate POST RPS, **unique** slots | No overlap violations in DB audit query |
| **P4** | Integrator retries | `POST` + `Idempotency-Key` | Parallel identical POSTs | 1 row; all success responses same `id` |
| **P5** | Browse then book (stale check) | `GET check` → `POST` | Mixed 70/30 read/write | Contention path still **409**, never double row |
| **P6** | Cancel frees capacity (P4 product) | `POST cancel` + `GET check` | Cancel subset after P3 | SC-007 spot-check: slot bookable after cancel |
| **P7** | Discovery prefetch | `GET dealership`, `GET service-types` | Light constant RPS | 200; no effect on book correctness |

Map to **constitution**: P2/P4 prove **Provable resource integrity**; P1/P5 prove read/write path does not drift under load.

---

## 3. Assumed production shape (documented assumption)

Use these for sizing; adjust in SDD if the dealership profile changes.

| Parameter | Assumed value | Rationale |
|-----------|---------------|-----------|
| Dealerships | 1 (demo seed) | Assessment single-tenant |
| Technicians / bays | 2 each (Flyway); **26×26** after `perf/sql/perf-prep.sql` | Seed vs local WM-A stress |
| Peak book RPS | 5–20 | Small integrator + web |
| Peak availability RPS | 20–80 | Range scans heavier than commits |
| Concurrent hot-slot burst | 10–50 | SC-006 stress beyond IT |
| Think time | 0s (stress), 1–3s (realistic mix) | Two profiles |

**Single JVM + PostgreSQL 16** (Compose/local) is the baseline environment. Container `app` profile optional for parity.

---

## 4. Workload models

### WM-A — Realistic integrator (default soak, 15–30 min)

- 70% `GET .../availability` (7-day window, oil change type).
- 25% `POST /appointments` (unique future slots, auto-assign).
- 5% `GET .../availability/check` then conditional POST.
- Anonymous + optional 10% JWT book (no Keycloak in load harness unless AS profile up).

**Pass**: error rate &lt; 1% excluding expected **409**; **zero** double-book audit failures.

### WM-B — Hot-slot storm (short, 2–5 min)

- Fixed `startTime` T, N virtual users, same dealership/service type, different vehicles.
- Ramp 0 → N in 30s, hold 2 min.

**Pass**: exactly 1 success per T per resource contention group; `booking.conflicts` ≈ N-1 (Micrometer).

### WM-C — Idempotency storm

- 20–30 parallel POSTs, same body + same `Idempotency-Key`.

**Pass**: 1 appointment id; all **201** bodies identical (after replay settles).

### WM-D — Availability scrape (read-heavy)

- Sustained `GET range` at increasing RPS until p95 &gt; threshold or CPU saturates.

**Pass**: no 5xx; document breakpoint RPS; **no requirement** to hit a latency number for Keyloop.

### WM-E — Lock timeout edge (optional)

- Artificial slow DB or `jakarta.persistence.lock.timeout` already 5000ms — high contention on **same two rows**.

**Pass**: losers get **409** or documented lock timeout response (`LockTimeoutIT` behavior), no hung transactions consuming pool.

---

## 5. Service level objectives (informational)

Not Keyloop gates — **record in SDD after first run**:

| Endpoint class | Suggested p95 (local Compose, 2 vCPU) | Notes |
|----------------|-------------------------------------|--------|
| `GET check` | &lt; 200 ms | Read-only TX |
| `GET range` (7d) | &lt; 500 ms | Grid + catalog |
| `POST book (no contention)` | &lt; 300 ms | Includes locks |
| `POST book (contention)` | &lt; 2 s or **409** fast | Lock wait |

If p95 exceeds targets, **investigate before tuning latency** (indexes, N+1, pool size, virtual threads per SDD §10).

---

## 6. Tooling recommendation

| Layer | Tool | Why |
|-------|------|-----|
| **Load generator** | **[k6](https://k6.io)** (TypeScript/JavaScript) in `perf/` | Scriptable flows (P5), good CI, JSON metrics |
| **Alternate** | Gatling (Scala) if team prefers JVM-only | |
| **DB audit** | SQL post-run or continuous sampler | Count overlapping CONFIRMED rows |
| **Metrics** | Prometheus scrape `/actuator/prometheus` + `booking.conflicts` | Align with T040 |

Suggested layout:

```text
perf/
  README.md
  k6/
    config.js              # base URL, demo UUIDs
    scenarios/
      p2-hot-slot.js       # WM-B
      p3-steady-book.js    # WM-A write slice
      p1-availability.js # WM-D
      p4-idempotency.js    # WM-C
  sql/
    overlap-audit.sql      # zero-row expectation
```

Gradle `*IT` stays the **correctness gate**; k6 runs in **nightly** or manual `perf/README.md` workflow.

---

## 7. Environment & prerequisites

```bash
docker compose up -d
./gradlew bootRun
# optional: SPRING_PROFILES_ACTIVE=json for log correlation
```

| Check | Command |
|-------|---------|
| API ready | `GET /actuator/health` |
| Seed present | Flyway V2 demo UUIDs |
| Metrics | `GET /actuator/prometheus` (internal) |

**Data hygiene**: use slot times in **2035+** UTC per journey; **purge** or fresh DB for long soak to avoid exhausting catalog.

---

## 8. Execution procedure

1. **Baseline** — single-threaded 1× each scenario; capture latency (smoke).
2. **WM-B** — hot-slot; run **overlap-audit.sql** immediately after.
3. **WM-C** — idempotency storm; verify row count.
4. **WM-A** — 30 min soak; sample audit every 5 min.
5. **WM-D** — ramp RPS until breakpoint; record max sustainable RPS.
6. **Report** — fill §9 template; append to SDD §10 or `docs/performance-results-<date>.md`.

---

## 9. Pass / fail criteria (hard vs soft)

### Hard (must pass — core requirements)

| Check | Criterion |
|-------|-----------|
| Double-book audit | **0** overlapping CONFIRMED appointments on same tech or bay |
| P2 hot slot | **1** success per contested slot per test run |
| P4 idempotency | **1** appointment row per key under parallel POST |
| HTTP 5xx | &lt; 0.1% excluding deliberate lock-timeout tests |
| Partial row | **0** appointments without customer/vehicle/tech/bay (SC-001) |

### Soft (document only)

- p95/p99 vs §5 table.
- CPU/memory on API and Postgres.
- Connection pool saturation (Hikari).
- `booking.conflicts` rate vs booking RPS.

**Constitution**: failing hard checks blocks release; soft checks inform SDD assumptions.

---

## 10. Overlap audit query (oracle)

Run against `appointmentscheduler` after contention tests:

```sql
-- Technician overlaps among CONFIRMED (half-open [start, end))
SELECT a.id, b.id, a.technician_id, a.start_at, a.end_at, b.start_at, b.end_at
FROM appointment a
JOIN appointment b ON a.technician_id = b.technician_id
  AND a.id < b.id
  AND a.status = 'CONFIRMED' AND b.status = 'CONFIRMED'
  AND a.start_at < b.end_at AND b.start_at < a.end_at;
-- Expect 0 rows

-- Repeat for service_bay_id
```

Optional: automate in k6 `teardown()` via JDBC or a guarded admin-only audit endpoint (**not** in baseline API).

---

## 11. CI integration

| Job | When | Scenarios |
|-----|------|-----------|
| **PR** | No full perf (keep `gradlew test`) | — |
| **Nightly / manual** | `workflow_dispatch` | WM-B + WM-C + audit (5–10 min) |
| **Pre-release** | Tag | WM-A soak 30 min |

Align with [gateway-rate-limit.md](./gateway-rate-limit.md): perf lab may **disable** gateway 429 to measure app capacity; production stays rate-limited.

---

## 12. Implementation backlog (next steps)

1. Add `perf/` with k6 scripts **P1–P4** mapped to §2 table.
2. Add `perf/sql/overlap-audit.sql` and wire k6 `handleSummary` + exit code on audit failure.
3. Add `docs/e2e-run.md`-style **`docs/perf-run.md`** with exact commands.
4. Optional: GitHub Actions `perf.yml` (nightly, non-blocking until baseline exists).
5. Update SDD §10 with first measured breakpoint and contention latency.

---

## 13. Traceability

| Perf ID | Spec / SC | Automated functional twin |
|---------|-----------|-----------------------------|
| P2 | FR-009, SC-006 | `ConcurrentBookingIT` |
| P4 | FR-010c | `BookingIdempotencyConcurrentIT` |
| P5 | FR-010a | `AvailabilityStaleCheckIT` |
| P6 | SC-007 | cancel + availability ITs |
| Lock | FR-009 | `LockTimeoutIT` |