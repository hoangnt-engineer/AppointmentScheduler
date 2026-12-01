# Ramp K6_MAX_VUS in steps until HTTP failures / latency / mix breach ceiling limits.
param(
    [string]$BaseUrl = $env:K6_BASE_URL,
    [int[]]$VuSteps = @(150, 300, 600, 900, 1200, 1500, 2000, 2500),
    [string]$Hold = "75s",
    [double]$MaxFailRate = 0.08,
    [double]$MinMixOk = 0.88,
    [double]$MaxBookP95Ms = 12000,
    [int]$ExtraPairs = 96,
    [switch]$SkipPrep
)

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "PerfScriptCommon.ps1")
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
$Scenario = Join-Path $RepoRoot "perf/k6/scenarios/stress-max-local.js"
$K6 = if (Get-Command k6 -ErrorAction SilentlyContinue) { "k6" } else { "C:\Program Files\k6\k6.exe" }

if (-not $BaseUrl) { $BaseUrl = "http://localhost:8085" }
Assert-LocalK6BaseUrl $BaseUrl
$env:K6_BASE_URL = $BaseUrl
Remove-Item Env:K6_VUS, Env:K6_DURATION, Env:K6_ITERATIONS, Env:K6_STAGES -ErrorAction SilentlyContinue

if (-not $SkipPrep) {
    & (Join-Path $PSScriptRoot "Invoke-PerfPrep.ps1") -Force -ExtraPairs $ExtraPairs
}

$stamp = [DateTimeOffset]::UtcNow.ToString("yyyyMMdd-HHmmss")
$reportDir = Join-Path $RepoRoot "perf/reports"
$summaryRows = @()
$lastGood = $null
$ceilingAt = $null

Write-Host "Ceiling probe: $($VuSteps -join ' -> ') VUs, hold=$Hold, API=$BaseUrl, fleet=$($ExtraPairs + 2) pairs" -ForegroundColor Cyan

Push-Location $RepoRoot
try {
    foreach ($vus in $VuSteps) {
        $env:RUN_ID = [string]([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds() + $vus)
        $jsonName = "$stamp-ceiling-$vus.json"
        $jsonPath = Join-Path $reportDir $jsonName

        Write-Host "`n--- Step: $vus VUs ---" -ForegroundColor Yellow
        & $K6 run -e "K6_MAX_VUS=$vus" -e "K6_STRESS_HOLD=$Hold" -e "K6_CEILING_PROBE=1" -e "PERF_REPORT_STAMP=$stamp-ceiling-$vus" $Scenario
        $k6Exit = $LASTEXITCODE

        $glob = Join-Path $reportDir "$stamp-ceiling-$vus-stress-max.json"
        if (-not (Test-Path $glob)) {
            Write-Warning "Missing $glob"
            $ceilingAt = $vus
            break
        }

        $data = Get-Content -Raw $glob | ConvertFrom-Json
        $m = $data.metrics
        $failRate = [double]($m.'http_req_failed'.values.rate)
        $mixRate = if ($m.'realistic_mix_ok') { [double]$m.'realistic_mix_ok'.values.rate } else { 1.0 }
        $bookP95 = if ($m.book_latency) { [double]$m.book_latency.values.'p(95)' } else { 0 }
        $readP95 = if ($m.read_range_latency) { [double]$m.read_range_latency.values.'p(95)' } else { 0 }
        $b201 = [int]($m.booking_201.values.count)
        $b409 = [int]($m.booking_409.values.count)

        $breach = ($failRate -gt $MaxFailRate) -or ($mixRate -lt $MinMixOk) -or ($bookP95 -gt $MaxBookP95Ms)
        $row = [pscustomobject]@{
            VUs      = $vus
            FailRate = [math]::Round($failRate * 100, 2)
            MixOk    = [math]::Round($mixRate * 100, 2)
            BookP95  = [math]::Round($bookP95, 0)
            ReadP95  = [math]::Round($readP95, 0)
            Book201  = $b201
            Book409  = $b409
            Breach   = $breach
            K6Exit   = $k6Exit
        }
        $summaryRows += $row
        Write-Host ("  fail={0}% mix={1}% book_p95={2}ms read_p95={3}ms 201={4} 409={5} breach={6}" -f `
            $row.FailRate, $row.MixOk, $row.BookP95, $row.ReadP95, $row.Book201, $row.Book409, $row.Breach)

        if (-not $breach) {
            $lastGood = $vus
        } else {
            $ceilingAt = $vus
            Write-Host "Ceiling hit at $vus VUs (last good: $lastGood)" -ForegroundColor Red
            break
        }
    }

    if (-not $ceilingAt -and $summaryRows.Count -gt 0) {
        $lastGood = $VuSteps[-1]
        Write-Host "No breach through max step $($VuSteps[-1]) VUs — raise -VuSteps or tighten limits." -ForegroundColor Green
    }

    Get-Content -Raw (Join-Path $RepoRoot "perf/sql/overlap-audit-exit.sql") | docker compose exec -T postgres psql -U appointmentscheduler -d appointmentscheduler

    $md = @(
        "# Stress ceiling $stamp",
        "",
        "API: $BaseUrl · hold: $Hold · fleet: $($ExtraPairs + 2) tech×bay",
        "",
        "**Last sustained OK:** $lastGood VUs",
        "**Ceiling (first breach):** $ceilingAt",
        "",
        "| VUs | fail% | mix% | book p95 ms | read p95 ms | 201 | 409 | breach |",
        "|-----|-------|------|-------------|-------------|-----|-----|--------|"
    )
    foreach ($r in $summaryRows) {
        $md += "| $($r.VUs) | $($r.FailRate) | $($r.MixOk) | $($r.BookP95) | $($r.ReadP95) | $($r.Book201) | $($r.Book409) | $($r.Breach) |"
    }
    $mdPath = Join-Path $reportDir "$stamp-ceiling.md"
    $md -join "`n" | Set-Content -Path $mdPath -Encoding UTF8

    $html = @"
<!DOCTYPE html><html><head><meta charset="utf-8"/><title>Ceiling $stamp</title></head>
<body>
<h1>Stress ceiling</h1>
<p>Last OK: <strong>$lastGood</strong> VUs · First breach: <strong>$ceilingAt</strong></p>
<pre>$($md -join "`n")</pre>
</body></html>
"@
    $htmlPath = Join-Path $reportDir "index-ceiling-$stamp.html"
    $html | Set-Content -Path $htmlPath -Encoding UTF8
    Write-Host "`nReport: $htmlPath" -ForegroundColor Green
    docker stats appointment-scheduler-app-perf --no-stream 2>$null
} finally {
    Pop-Location
}