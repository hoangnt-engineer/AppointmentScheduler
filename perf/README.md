# Performance tests (k6)

Load scripts prove scheduling invariants under concurrency (FR-009, SC-006, FR-010c).

**Runbook:** [docs/perf-run.md](../docs/perf-run.md)

```text
perf/
  k6/config.js
  k6/lib/checks.js
  k6/scenarios/     # P2, P4, optional P1/P3
  sql/overlap-audit.sql
  scripts/          # k6 + DB audit wrappers
```