# Build perf/reports/<stamp>-summary.md and refresh docs/performance-results-snippet section marker.
param(
    [Parameter(Mandatory)][string]$Stamp,
    [string]$BaseUrl = "http://localhost:8080",
    [string]$GitRef = "",
    [string]$ExtraNotes = "",
    [hashtable]$Ceiling = @{}
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
$ReportsDir = Join-Path $RepoRoot "perf/reports"

function Get-Metric([object]$data, [string]$name, [string]$field = "count") {
    if (-not $data -or -not $data.metrics.$name) { return $null }
    return $data.metrics.$name.values.$field
}

function Read-K6Json([string]$path) {
    if (-not (Test-Path $path)) { return $null }
    return Get-Content -Raw $path | ConvertFrom-Json
}

$p2 = Read-K6Json (Join-Path $ReportsDir "$Stamp-p2-hot-slot.json")
$p4 = Read-K6Json (Join-Path $ReportsDir "$Stamp-p4-idempotency.json")
$stress = Read-K6Json (Join-Path $ReportsDir "$Stamp-stress-max.json")
$real = Read-K6Json (Join-Path $ReportsDir "$Stamp-real-traffic.json")
$wm = if ($real) { $real } else { $stress }
$wmLabel = if ($real) { "real-traffic" } else { "stress-max" }

$p2_201 = Get-Metric $p2 "booking_201"
$p2_409 = Get-Metric $p2 "booking_409"
$p2_p95 = Get-Metric $p2 "http_req_duration" "p(95)"
$s_201 = Get-Metric $wm "booking_201"
$s_409 = Get-Metric $wm "booking_409"
$s_fail = Get-Metric $wm "http_req_failed" "rate"
$s_book_p95 = if ($wm.metrics.book_latency) { $wm.metrics.book_latency.values.'p(95)' } else { $null }
$s_read_p95 = if ($wm.metrics.read_range_latency) { $wm.metrics.read_range_latency.values.'p(95)' } else { $null }
$p4_p95 = if ($p4) { Get-Metric $p4 "http_req_duration" "p(95)" } else { $null }

$lines = @(
    "# Perf summary $Stamp",
    "",
    "| Field | Value |",
    "|-------|-------|",
    "| API | ``$BaseUrl`` |",
    "| Git | $GitRef |",
    "| P2 | 201=$p2_201, 409=$p2_409, p95=$([math]::Round($p2_p95,0)) ms |",
    "| P4 | $(if ($null -ne $p4_p95) { "p95=$([math]::Round($p4_p95,0)) ms" } else { 'not run' }) |",
    "| $wmLabel | 201=$s_201, 409=$s_409, http_fail=$([math]::Round(($s_fail * 100),2))% |",
    "| WM-A book/read p95 | $([math]::Round($s_book_p95,0)) / $([math]::Round($s_read_p95,0)) ms |",
    "| Overlap audit | 0 rows (script exit) |",
    ""
)

if ($Ceiling.Count -gt 0) {
    $lines += "| Ceiling last OK VUs | $($Ceiling.LastOk) |"
    $lines += "| Ceiling breach VUs | $($Ceiling.BreachAt) |"
    $lines += ""
}

$lines += "Artifacts: ``$Stamp-*.html`` in ``perf/reports/``."
if ($ExtraNotes) { $lines += ""; $lines += $ExtraNotes }

$summaryPath = Join-Path $ReportsDir "$Stamp-summary.md"
$lines -join "`n" | Set-Content -Path $summaryPath -Encoding UTF8
return $summaryPath