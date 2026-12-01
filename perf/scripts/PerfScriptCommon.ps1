function Assert-LocalK6BaseUrl {
    param([string]$BaseUrl)
    if ($BaseUrl -notmatch '^https?://(localhost|127\.0\.0\.1)(:\d+)?(/.*)?$') {
        Write-Error "K6_BASE_URL must target localhost (got: $BaseUrl). Refusing to run destructive load."
        exit 1
    }
}

function Get-PerfTurnoverMinutes {
    if ($env:PERF_TURNOVER_MINUTES) {
        return $env:PERF_TURNOVER_MINUTES
    }
    return "0"
}

function Invoke-OverlapAudit {
    param([string]$RepoRoot)
    $AuditSql = Join-Path $RepoRoot "perf/sql/overlap-audit-exit.sql"
    $turnover = Get-PerfTurnoverMinutes
    Push-Location $RepoRoot
    try {
        Get-Content -Raw $AuditSql | docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -v turnover_minutes=$turnover -U appointmentscheduler -d appointmentscheduler
        if ($LASTEXITCODE -ne 0) {
            Write-Error "Overlap audit failed (turnover_minutes=$turnover; match scheduling.turnover-minutes on API)."
            exit 1
        }
    } finally {
        Pop-Location
    }
}