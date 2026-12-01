# Build API image, start fixed CPU/RAM container, prep data, run max-load k6 + HTML report.
param(
    [string]$CpuLimit = $env:PERF_CPU_LIMIT,
    [string]$MemLimit = $env:PERF_MEM_LIMIT,
    [string]$HostPort = $env:PERF_API_HOST_PORT,
    [int]$ExtraPairs = 64,
    [int]$P2Vus = 100,
    [int]$MaxVus = 150,
    [string]$StressHold = "3m",
    [switch]$SkipBuild,
    [switch]$SkipPrep
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
$Gradlew = Join-Path $RepoRoot "gradlew.bat"
$Backend = Join-Path $RepoRoot "backend"

if (-not $CpuLimit) { $CpuLimit = "2.0" }
if (-not $MemLimit) { $MemLimit = "2g" }
if (-not $HostPort) { $HostPort = "8085" }

$env:PERF_CPU_LIMIT = $CpuLimit
$env:PERF_MEM_LIMIT = $MemLimit
$env:PERF_MEM_RESERVATION = $MemLimit
$env:PERF_API_HOST_PORT = $HostPort
$baseUrl = "http://localhost:$HostPort"
$env:K6_BASE_URL = $baseUrl

Remove-Item Env:K6_VUS, Env:K6_DURATION, Env:K6_ITERATIONS, Env:K6_STAGES -ErrorAction SilentlyContinue

$K6 = if (Get-Command k6 -ErrorAction SilentlyContinue) { "k6" } else { "C:\Program Files\k6\k6.exe" }
$stamp = [DateTimeOffset]::UtcNow.ToString("yyyyMMdd-HHmmss")
$env:RUN_ID = [string][DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()

Push-Location $RepoRoot
try {
    if (-not $SkipBuild) {
        Write-Host "Building bootJar..." -ForegroundColor Cyan
        & $Gradlew bootJar --no-daemon
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }

    Write-Host "Docker perf stack (CPU=$CpuLimit, RAM=$MemLimit, API :$HostPort)..." -ForegroundColor Cyan
    docker compose up -d postgres
    docker compose --profile perf up -d --build app-perf
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    $deadline = (Get-Date).AddMinutes(3)
    do {
        try {
            $h = Invoke-WebRequest -Uri "$baseUrl/actuator/health" -UseBasicParsing -TimeoutSec 5
            if ($h.StatusCode -eq 200) { break }
        } catch { Start-Sleep -Seconds 3 }
        if ((Get-Date) -gt $deadline) {
            Write-Error "API not healthy at $baseUrl"
            docker compose logs app-perf --tail 40
            exit 1
        }
    } while ($true)

    & (Join-Path $PSScriptRoot "Invoke-PerfPrep.ps1") -Force -SkipPrep:$SkipPrep -ExtraPairs $ExtraPairs

    Write-Host "=== P2 (VUs=$P2Vus) ===" -ForegroundColor Cyan
    & $K6 run -e "K6_P2_VUS=$P2Vus" -e "PERF_REPORT_STAMP=$stamp" "perf/k6/scenarios/p2-hot-slot.js"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    Get-Content -Raw "perf/sql/overlap-audit-exit.sql" | docker compose exec -T postgres psql -U appointmentscheduler -d appointmentscheduler

    Write-Host "=== Stress-max (VUs=$MaxVus, hold=$StressHold) ===" -ForegroundColor Cyan
    & $K6 run -e "PERF_REPORT_STAMP=$stamp" -e "K6_STRESS_HOLD=$StressHold" -e "K6_MAX_VUS=$MaxVus" "perf/k6/scenarios/stress-max-local.js"
    $stressExit = $LASTEXITCODE
    Get-Content -Raw "perf/sql/overlap-audit-exit.sql" | docker compose exec -T postgres psql -U appointmentscheduler -d appointmentscheduler

    $indexPath = Join-Path $RepoRoot "perf/reports/index-docker.html"
    @"
<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"/><title>Docker perf $stamp</title></head>
<body>
<h1>Docker perf <code>$stamp</code></h1>
<p>API: $baseUrl · CPU limit: $CpuLimit · RAM: $MemLimit · fleet: $($ExtraPairs + 2) tech × $($ExtraPairs + 2) bays</p>
<ul>
<li><a href="$stamp-p2-hot-slot.html">P2</a></li>
<li><a href="$stamp-stress-max.html">Stress-max</a> (k6 exit $stressExit)</li>
</ul>
</body></html>
"@ | Set-Content -Path $indexPath -Encoding UTF8

    Write-Host "HTML: perf/reports/index-docker.html" -ForegroundColor Green
    docker stats appointment-scheduler-app-perf --no-stream
    exit $stressExit
} finally {
    Pop-Location
}