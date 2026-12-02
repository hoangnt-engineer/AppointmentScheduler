# Performance tests (k6)

Load scripts prove scheduling invariants under concurrency (FR-009, SC-006, FR-010c).

**Runbook:** [docs/perf-run.md](../docs/perf-run.md)

```text
perf/
  k6/config.js
  k6/lib/checks.js
  k6/scenarios/     # P2, P4, real-traffic (business), stress-max optional
  sql/perf-prep.sql   # clean + seed fleet before load
  sql/overlap-audit.sql
  k6/lib/k6-report-html/  # vendored https://github.com/fziviello/k6-report-html
  k6/lib/summary-export.js
  reports/          # k6 JSON + Bootstrap HTML per scenario (gitignored)
  scripts/          # run-real-traffic-perf.ps1 (recommended), run-perf-suite.ps1, prep
```