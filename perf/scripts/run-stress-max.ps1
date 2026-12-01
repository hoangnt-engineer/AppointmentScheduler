# Max local stress: hot-slot booking RPS + availability flood, then overlap audit.
param(
    [string]$BaseUrl = $env:K6_BASE_URL,
    [int]$MaxVus = 0,
    [int]$PeakRps = 0
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
$Scenario = Join-Path $RepoRoot "perf/k6/scenarios/stress-max-local.js"
$AuditSql = Join-Path $RepoRoot "perf/sql/overlap-audit-exit.sql"

if (-not $BaseUrl) { $BaseUrl = "http://localhost:8080" }
$env:K6_BASE_URL = $BaseUrl
if ($MaxVus -gt 0) { $env:K6_MAX_VUS = [string]$MaxVus }
if ($PeakRps -gt 0) { $env:K6_PEAK_RPS = [string]$PeakRps }
if (-not $env:RUN_ID) { $env:RUN_ID = [string][DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds() }

$mv = if ($env:K6_MAX_VUS) { $env:K6_MAX_VUS } else { "100" }
$pr = if ($env:K6_PEAK_RPS) { $env:K6_PEAK_RPS } else { "50" }
Write-Host "Stress: K6_MAX_VUS=$mv K6_PEAK_RPS=$pr"

Push-Location $RepoRoot
try {
    k6 run $Scenario
    $k6Exit = $LASTEXITCODE

    Get-Content -Raw $AuditSql | docker compose exec -T postgres psql -U appointmentscheduler -d appointmentscheduler
    if ($LASTEXITCODE -ne 0) {
        Write-Error "Overlap audit failed."
        exit 1
    }
    exit $k6Exit
} finally {
    Pop-Location
}