# Overlap + data/idempotency/index audit on compose Postgres.
$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
Push-Location $RepoRoot
try {
    Get-Content -Raw "perf/sql/overlap-audit-exit.sql" | docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U appointmentscheduler -d appointmentscheduler
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    Get-Content -Raw "perf/sql/data-integrity-audit.sql" | docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U appointmentscheduler -d appointmentscheduler
    exit $LASTEXITCODE
} finally {
    Pop-Location
}