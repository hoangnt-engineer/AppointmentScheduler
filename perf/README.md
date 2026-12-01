# Performance tests (k6)

Load scripts prove scheduling invariants under concurrency (FR-009, SC-006, FR-010c).

**Runbook:** [docs/perf-run.md](../docs/perf-run.md)

```text
perf/
  k6/config.js
  k6/lib/checks.js
  k6/scenarios/     # P2, P4, optional P1/P3
  sql/perf-prep.sql   # clean + seed fleet before load
  sql/overlap-audit.sql
  reports/          # k6 summary JSON/HTML (gitignored)
  scripts/          # Invoke-PerfPrep, run-docker-perf.ps1, k6 + audit
```