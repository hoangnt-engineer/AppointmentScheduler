#!/usr/bin/env bash
# Run P2 hot-slot k6 scenario then DB overlap audit (exit 1 on failure).
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
SCENARIO="$REPO_ROOT/perf/k6/scenarios/p2-hot-slot.js"
AUDIT_SQL="$REPO_ROOT/perf/sql/overlap-audit-exit.sql"

export K6_BASE_URL="${K6_BASE_URL:-http://localhost:8080}"
export RUN_ID="${RUN_ID:-$(date +%s)}"

cd "$REPO_ROOT"
k6 run "$SCENARIO"
docker compose exec -T postgres psql -U appointmentscheduler -d appointmentscheduler < "$AUDIT_SQL"
echo "P2 + overlap audit OK."