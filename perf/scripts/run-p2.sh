#!/usr/bin/env bash
# Run P2 hot-slot k6 scenario then DB overlap audit (exit 1 on failure).
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
SCENARIO="$REPO_ROOT/perf/k6/scenarios/p2-hot-slot.js"
AUDIT_SQL="$REPO_ROOT/perf/sql/overlap-audit-exit.sql"
TURNOVER="${PERF_TURNOVER_MINUTES:-0}"

export K6_BASE_URL="${K6_BASE_URL:-http://localhost:8080}"
export RUN_ID="${RUN_ID:-$(date +%s)}"

case "$K6_BASE_URL" in
  http://localhost:*|http://127.0.0.1:*) ;;
  *)
    echo "K6_BASE_URL must be localhost (got: $K6_BASE_URL)" >&2
    exit 1
    ;;
esac

cd "$REPO_ROOT"
if [[ "${SKIP_PREP:-0}" != "1" ]]; then
  "$REPO_ROOT/perf/scripts/perf-prep.sh"
else
  echo "Perf prep skipped (SKIP_PREP=1)."
fi

k6 run "$SCENARIO"
docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -v turnover_minutes="$TURNOVER" -U appointmentscheduler -d appointmentscheduler < "$AUDIT_SQL"
echo "P2 + overlap audit OK."