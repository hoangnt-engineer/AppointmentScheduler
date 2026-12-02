# Full correctness + capacity gate: prep → P2 → P4 → stress-max → overlap audits → HTML index + summary.
param(
    [string]$BaseUrl = $env:K6_BASE_URL,
    [int]$ExtraPairs = 250,
    [string]$P2Vus = "100",
    [int]$MaxVus = 150,
    [string]$StressHold = "90s",
    [string]$ReportStamp = "",
    [switch]$SkipPrep,
    [switch]$SkipIndex
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
$ReportsDir = Join-Path $RepoRoot "perf/reports"
$K6 = if (Get-Command k6 -ErrorAction SilentlyContinue) { "k6" } else { "C:\Program Files\k6\k6.exe" }

. (Join-Path $PSScriptRoot "PerfScriptCommon.ps1")
if (-not $BaseUrl) { $BaseUrl = "http://localhost:8085" }
Assert-LocalK6BaseUrl $BaseUrl
$env:K6_BASE_URL = $BaseUrl
Remove-Item Env:K6_VUS, Env:K6_DURATION, Env:K6_ITERATIONS, Env:K6_STAGES -ErrorAction SilentlyContinue

$stamp = if ($ReportStamp) { $ReportStamp } else { [DateTimeOffset]::UtcNow.ToString("yyyyMMdd-HHmmss") }
$env:RUN_ID = [string][DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
$gitRef = try { (git -C $RepoRoot rev-parse --short HEAD 2>$null) } catch { "n/a" }

& (Join-Path $PSScriptRoot "Invoke-PerfPrep.ps1") -SkipPrep:$SkipPrep -Force -ExtraPairs $ExtraPairs

Push-Location $RepoRoot
try {
    Write-Host "=== P2 (VUs=$P2Vus) ===" -ForegroundColor Cyan
    & $K6 run -e "K6_P2_VUS=$P2Vus" -e "PERF_REPORT_STAMP=$stamp" "perf/k6/scenarios/p2-hot-slot.js"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    Invoke-OverlapAudit $RepoRoot

    Write-Host "=== P4 idempotency (parallel=$P2Vus) ===" -ForegroundColor Cyan
    & $K6 run -e "K6_P2_VUS=$P2Vus" -e "PERF_REPORT_STAMP=$stamp" "perf/k6/scenarios/p4-idempotency.js"
    $p4Exit = $LASTEXITCODE

    Write-Host "=== stress-max (VUs=$MaxVus, hold=$StressHold) ===" -ForegroundColor Cyan
    & $K6 run -e "PERF_REPORT_STAMP=$stamp" -e "K6_STRESS_HOLD=$StressHold" -e "K6_MAX_VUS=$MaxVus" "perf/k6/scenarios/stress-max-local.js"
    $stressExit = $LASTEXITCODE
    Invoke-OverlapAudit $RepoRoot

    $summaryPath = & (Join-Path $PSScriptRoot "Write-PerfSummary.ps1") -Stamp $stamp -BaseUrl $BaseUrl -GitRef $gitRef `
        -ExtraNotes "Fleet: $($ExtraPairs + 2) tech×bay after perf-prep."

    if (-not $SkipIndex) {
        $indexPath = Join-Path $ReportsDir "index.html"
        @"
<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"/><title>Perf suite $stamp</title>
<style>body{font-family:system-ui,sans-serif;margin:2rem} ul{line-height:1.8}</style></head>
<body>
<h1>Perf suite <code>$stamp</code></h1>
<p>API: <code>$BaseUrl</code> · fleet $($ExtraPairs + 2) · git <code>$gitRef</code></p>
<p>Strategy: <a href="../../docs/perf-test-matrix.md">perf-test-matrix.md</a> · Plan: <a href="../../docs/api-performance-test-plan.md">api-performance-test-plan.md</a></p>
<ul>
<li><a href="$stamp-p2-hot-slot.html">P2 hot-slot</a></li>
<li><a href="$stamp-p4-idempotency.html">P4 idempotency</a> (k6 exit $p4Exit)</li>
<li><a href="$stamp-stress-max.html">stress-max WM-A</a> (k6 exit $stressExit)</li>
<li><a href="$stamp-summary.md">Summary (markdown)</a></li>
</ul>
</body></html>
"@ | Set-Content -Path $indexPath -Encoding UTF8
        Write-Host "Index: $indexPath" -ForegroundColor Green
    }
    Write-Host "Summary: $summaryPath" -ForegroundColor Green
    if ($p4Exit -ne 0) { exit $p4Exit }
    exit $stressExit
} finally {
    Pop-Location
}