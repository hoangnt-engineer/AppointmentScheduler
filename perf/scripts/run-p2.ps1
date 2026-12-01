# Run P2 hot-slot k6 scenario then DB overlap audit (exit 1 on failure).
param(
    [string]$BaseUrl = $env:K6_BASE_URL,
    [string]$Vus = $env:K6_VUS
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
$Scenario = Join-Path $RepoRoot "perf/k6/scenarios/p2-hot-slot.js"
$AuditSql = Join-Path $RepoRoot "perf/sql/overlap-audit-exit.sql"

if (-not $BaseUrl) { $BaseUrl = "http://localhost:8080" }
$env:K6_BASE_URL = $BaseUrl
if ($Vus) { $env:K6_VUS = $Vus }
if (-not $env:RUN_ID) { $env:RUN_ID = [string][DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds() }

Push-Location $RepoRoot
try {
    k6 run $Scenario
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    Get-Content -Raw $AuditSql | docker compose exec -T postgres psql -U appointmentscheduler -d appointmentscheduler
    if ($LASTEXITCODE -ne 0) {
        Write-Error "Overlap audit failed (expected zero CONFIRMED overlaps)."
        exit 1
    }
    Write-Host "P2 + overlap audit OK."
} finally {
    Pop-Location
}