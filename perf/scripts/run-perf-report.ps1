# Full perf gate: prep → P2 + audit → stress-max + audit → index HTML.
param(
    [string]$BaseUrl = $env:K6_BASE_URL,
    [string]$P2Vus = "100",
    [int]$MaxVus = 0,
    [switch]$SkipPrep
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
$ReportsDir = Join-Path $RepoRoot "perf/reports"
$K6 = if (Get-Command k6 -ErrorAction SilentlyContinue) { "k6" } else { "C:\Program Files\k6\k6.exe" }

if (-not (Test-Path $K6) -and -not (Get-Command k6 -ErrorAction SilentlyContinue)) {
    Write-Error "k6 not found. Install k6 or set path to k6.exe"
    exit 1
}

if (-not $BaseUrl) { $BaseUrl = "http://localhost:8080" }
$env:K6_BASE_URL = $BaseUrl
$stamp = [DateTimeOffset]::UtcNow.ToString("yyyyMMdd-HHmmss")
$env:RUN_ID = [string][DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
Remove-Item Env:K6_VUS, Env:K6_DURATION, Env:K6_ITERATIONS, Env:K6_STAGES, Env:K6_SCENARIO -ErrorAction SilentlyContinue

New-Item -ItemType Directory -Force -Path $ReportsDir | Out-Null

& (Join-Path $PSScriptRoot "Invoke-PerfPrep.ps1") -SkipPrep:$SkipPrep -Force

Push-Location $RepoRoot
try {
    Write-Host "=== P2 hot-slot (VUs=$P2Vus) ===" -ForegroundColor Cyan
    Remove-Item Env:K6_VUS -ErrorAction SilentlyContinue
    & $K6 run -e "K6_P2_VUS=$P2Vus" -e "PERF_REPORT_STAMP=$stamp" "perf/k6/scenarios/p2-hot-slot.js"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    Get-Content -Raw "perf/sql/overlap-audit-exit.sql" | docker compose exec -T postgres psql -U appointmentscheduler -d appointmentscheduler
    if ($LASTEXITCODE -ne 0) { Write-Error "Overlap audit after P2 failed."; exit 1 }

    Remove-Item Env:K6_VUS -ErrorAction SilentlyContinue
    Write-Host "=== Stress-max ===" -ForegroundColor Cyan
    $stressArgs = @("run", "-e", "PERF_REPORT_STAMP=$stamp", "-e", "K6_STRESS_HOLD=90s")
    if ($MaxVus -gt 0) { $stressArgs += @("-e", "K6_MAX_VUS=$MaxVus") }
    $stressArgs += "perf/k6/scenarios/stress-max-local.js"
    & $K6 @stressArgs
    $stressExit = $LASTEXITCODE

    Get-Content -Raw "perf/sql/overlap-audit-exit.sql" | docker compose exec -T postgres psql -U appointmentscheduler -d appointmentscheduler
    if ($LASTEXITCODE -ne 0) { Write-Error "Overlap audit after stress failed."; exit 1 }

    $p2Html = Join-Path $ReportsDir "$stamp-p2-hot-slot.html"
    $stressHtml = Join-Path $ReportsDir "$stamp-stress-max.html"
    $indexPath = Join-Path $ReportsDir "index.html"

    $p2Rel = "perf/reports/$stamp-p2-hot-slot.html"
    $stressRel = "perf/reports/$stamp-stress-max.html"
    $indexHtml = @"
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <title>Appointment Scheduler — perf report $stamp</title>
  <style>
    body { font-family: system-ui, sans-serif; margin: 2rem; }
    ul { line-height: 1.8; }
    .ok { color: #0d652d; }
    .warn { color: #b00020; }
  </style>
</head>
<body>
  <h1>Perf report <code>$stamp</code></h1>
  <p>API: <code>$BaseUrl</code> · P2 VUs: $P2Vus · overlap audit: <span class="ok">0 rows</span></p>
  <ul>
    <li><a href="$stamp-p2-hot-slot.html">P2 hot-slot</a></li>
    <li><a href="$stamp-stress-max.html">Stress-max WM-A</a> (k6 exit $stressExit)</li>
  </ul>
  <p>Raw JSON: <code>$stamp-p2-hot-slot.json</code>, <code>$stamp-stress-max.json</code></p>
</body>
</html>
"@
    Set-Content -Path $indexPath -Value $indexHtml -Encoding UTF8

    Write-Host ""
    Write-Host "HTML report: $indexPath" -ForegroundColor Green
    if (Test-Path $p2Html) { Write-Host "  P2: $p2Html" }
    if (Test-Path $stressHtml) { Write-Host "  Stress: $stressHtml" }

    exit $stressExit
} finally {
    Pop-Location
}