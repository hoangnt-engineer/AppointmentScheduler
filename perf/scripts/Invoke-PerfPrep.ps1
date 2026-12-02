# Reset demo-dealership appointments/idempotency and seed extra tech+bay pairs.
param(
    [switch]$SkipPrep,
    [switch]$Force,
    [int]$ExtraPairs = 24
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
$PrepSql = Join-Path $RepoRoot "perf/sql/perf-prep.sql"

if ($SkipPrep) {
    Write-Host "Perf prep skipped (-SkipPrep)."
    return
}

if ($ExtraPairs -lt 1 -or $ExtraPairs -gt 500) {
    Write-Error "ExtraPairs must be 1..500 (got $ExtraPairs)."
    exit 1
}

if (-not $Force -and $env:PERF_PREP_ALLOW -ne "1") {
    Write-Error @"
Destructive perf prep: deletes demo-dealership appointments and all booking_idempotency rows.
Set PERF_PREP_ALLOW=1 or pass -Force to Invoke-PerfPrep.ps1 (local Compose Postgres only).
"@
    exit 1
}

Write-Host "Perf prep: clean + seed $ExtraPairs extra tech/bay pairs (total $($ExtraPairs + 2) with demo)..."
Push-Location $RepoRoot
try {
    $sql = (Get-Content -Raw $PrepSql) -replace '__EXTRA_PAIRS__', "$ExtraPairs"
    $sql | docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U appointmentscheduler -d appointmentscheduler
    if ($LASTEXITCODE -ne 0) {
        Write-Error "perf-prep.sql failed."
        exit 1
    }
} finally {
    Pop-Location
}