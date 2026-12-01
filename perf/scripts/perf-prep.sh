#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"

if [[ "${PERF_PREP_ALLOW:-}" != "1" ]]; then
  echo "Refusing perf prep: set PERF_PREP_ALLOW=1 (destructive on local Compose Postgres)." >&2
  exit 1
fi

echo "Perf prep: clean load data + seed expanded fleet..."
docker compose -f "$ROOT/docker-compose.yml" exec -T postgres \
  psql -v ON_ERROR_STOP=1 -U appointmentscheduler -d appointmentscheduler \
  < "$ROOT/perf/sql/perf-prep.sql"