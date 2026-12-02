# P2 + P4 correctness gates, then WM-A real-traffic (modest VUs) with Docker CPU/RAM stats.
param(
    [string]$CpuLimit = $env:PERF_CPU_LIMIT,
    [string]$MemLimit = $env:PERF_MEM_LIMIT,
    [string]$HostPort = $env:PERF_API_HOST_PORT,
    [int]$ExtraPairs = 64,
    [int]$RealVus = 25,
    [string]$RealHold = "5m",
    [string]$P2Vus = "100",
    [switch]$SkipBuild
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
$ReportsDir = Join-Path $RepoRoot "perf/reports"
$Gradlew = Join-Path $RepoRoot "gradlew.bat"
$K6 = if (Get-Command k6 -ErrorAction SilentlyContinue) { "k6" } else { "C:\Program Files\k6\k6.exe" }

. (Join-Path $PSScriptRoot "PerfDockerMonitor.ps1")
. (Join-Path $PSScriptRoot "PerfScriptCommon.ps1")

if (-not $CpuLimit) { $CpuLimit = "2.0" }
if (-not $MemLimit) { $MemLimit = "2g" }
if (-not $HostPort) { $HostPort = "8085" }

$baseUrl = "http://localhost:$HostPort"
$env:K6_BASE_URL = $baseUrl
$stamp = [DateTimeOffset]::UtcNow.ToString("yyyyMMdd-HHmmss")
$env:RUN_ID = [string][DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
$gitRef = try { (git -C $RepoRoot rev-parse --short HEAD 2>$null) } catch { "n/a" }

$statsCsv = Join-Path $ReportsDir "$stamp-docker-stats.csv"
$statsHtml = Join-Path $ReportsDir "$stamp-docker-stats.html"

Push-Location $RepoRoot
try {
    if (-not $SkipBuild) {
        & $Gradlew bootJar --no-daemon
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }

    docker compose up -d postgres
    docker compose --profile perf up -d --build app-perf
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    $deadline = (Get-Date).AddMinutes(3)
    do {
        try {
            if ((Invoke-WebRequest -Uri "$baseUrl/actuator/health" -UseBasicParsing -TimeoutSec 5).StatusCode -eq 200) { break }
        } catch { Start-Sleep -Seconds 3 }
        if ((Get-Date) -gt $deadline) { throw "API not healthy at $baseUrl" }
    } while ($true)

    & (Join-Path $PSScriptRoot "Invoke-PerfPrep.ps1") -Force -ExtraPairs $ExtraPairs

    Write-Host "Docker stats → $statsCsv" -ForegroundColor Cyan
    Start-PerfDockerMonitor -CsvPath $statsCsv -IntervalSec 5

  # P2 + P4 gates
    $env:PERF_REPORT_STAMP = $stamp
    Remove-Item Env:K6_VUS -ErrorAction SilentlyContinue
    & $K6 run -e "K6_P2_VUS=$P2Vus" -e "PERF_REPORT_STAMP=$stamp" "perf/k6/scenarios/p2-hot-slot.js"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    Invoke-OverlapAudit $RepoRoot

    & $K6 run -e "K6_P2_VUS=$P2Vus" -e "PERF_REPORT_STAMP=$stamp" "perf/k6/scenarios/p4-idempotency.js"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

  # Real traffic (modest load)
    Write-Host "=== real-traffic ($RealVus VUs, hold $RealHold) ===" -ForegroundColor Cyan
    & $K6 run -e "PERF_REPORT_STAMP=$stamp" -e "K6_REAL_MAX_VUS=$RealVus" -e "K6_REAL_HOLD=$RealHold" "perf/k6/scenarios/real-traffic.js"
    $rtExit = $LASTEXITCODE
    Invoke-OverlapAudit $RepoRoot

    Stop-PerfDockerMonitor
    Write-DockerStatsHtml -CsvPath $statsCsv -HtmlPath $statsHtml -Title "CPU/RAM — real traffic $stamp"

    & (Join-Path $PSScriptRoot "Write-PerfSummary.ps1") -Stamp $stamp -BaseUrl $baseUrl -GitRef $gitRef `
        -ExtraNotes "Real traffic $RealVus VU · hold $RealHold · fleet $($ExtraPairs + 2) · CPU $CpuLimit · RAM $MemLimit"

    $integrityOut = (Get-Content -Raw "perf/sql/overlap-audit-exit.sql" | docker compose exec -T postgres psql -U appointmentscheduler -d appointmentscheduler 2>&1 | Out-String)
    $integrityOut += (Get-Content -Raw "perf/sql/data-integrity-audit.sql" | docker compose exec -T postgres psql -U appointmentscheduler -d appointmentscheduler 2>&1 | Out-String)

    $dashboard = & (Join-Path $PSScriptRoot "Write-PerfMasterHtml.ps1") -Stamp $stamp -BaseUrl $baseUrl -GitRef $gitRef `
        -CpuLimit $CpuLimit -MemLimit $MemLimit -FleetPairs ($ExtraPairs + 2) -IntegrityText $integrityOut -StatsCsv $statsCsv
    Copy-Item $dashboard (Join-Path $ReportsDir "index.html") -Force

    docker stats appointment-scheduler-app-perf appointment-scheduler-postgres --no-stream
    Write-Host "Dashboard: $dashboard" -ForegroundColor Green
    exit $rtExit
} finally {
    Stop-PerfDockerMonitor -ErrorAction SilentlyContinue
    Pop-Location
}