# Single dashboard HTML from k6 JSON + integrity + docker stats CSV.
param(
    [Parameter(Mandatory)][string]$Stamp,
    [string]$BaseUrl,
    [string]$GitRef = "",
    [string]$CpuLimit = "",
    [string]$MemLimit = "",
    [int]$FleetPairs = 98,
    [string]$IntegrityText = "",
    [string]$StatsCsv = ""
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
$ReportsDir = Join-Path $RepoRoot "perf/reports"
$Out = Join-Path $ReportsDir "index-perf-$Stamp.html"

function Read-Json($name) {
    $p = Join-Path $ReportsDir "$Stamp-$name.json"
    if (-not (Test-Path $p)) { return $null }
    Get-Content -Raw $p | ConvertFrom-Json
}

function M($data, $metric, $field = "count") {
    if (-not $data.metrics.$metric) { return $null }
    return $data.metrics.$metric.values.$field
}

$p2 = Read-Json "p2-hot-slot"
$p4 = Read-Json "p4-idempotency"
$stress = Read-Json "stress-max"
$real = Read-Json "real-traffic"
$wm = if ($real) { $real } else { $stress }
$wmSlug = if ($real) { "real-traffic" } else { "stress-max" }
$wmLabel = if ($real) { "real-traffic WM-A" } else { "stress-max WM-A" }

$p2Pass = $p2 -and (M $p2 "booking_201") -eq 1
$p4Pass = $p4 -and (M $p4 "checks" "rate") -ge 0.99

$rows = @(
    @{ Scenario = "P2 hot-slot (WM-B)"; Link = "$Stamp-p2-hot-slot.html"; Pass = $p2Pass;
       Detail = "201=$(M $p2 'booking_201'), 409=$(M $p2 'booking_409'), p95=$(M $p2 'http_req_duration' 'p(95)') ms" },
    @{ Scenario = "P4 idempotency (WM-C)"; Link = "$Stamp-p4-idempotency.html"; Pass = $p4Pass;
       Detail = "checks=$(if($p4){[math]::Round((M $p4 'checks' 'rate')*100,1)} else {'n/a'})%, p95=$(M $p4 'http_req_duration' 'p(95)') ms" },
    @{ Scenario = $wmLabel; Link = "$Stamp-$wmSlug.html"; Pass = $wm -and (M $wm "http_req_failed" "rate") -lt 0.05;
       Detail = "201=$(M $wm 'booking_201'), 409=$(M $wm 'booking_409'), book p95=$(if($wm.metrics.book_latency){$wm.metrics.book_latency.values.'p(95)'} else {''}) ms, read p95=$(if($wm.metrics.read_range_latency){$wm.metrics.read_range_latency.values.'p(95)'} else {''}) ms" }
)

$scenarioTable = ($rows | ForEach-Object {
    $st = if ($_.Pass) { '<span class="ok">PASS</span>' } else { '<span class="fail">FAIL</span>' }
    "<tr><td>$($_.Scenario)</td><td>$st</td><td>$($_.Detail)</td><td><a href=`"$($_.Link)`">detail</a></td></tr>"
}) -join "`n"

$statsBlock = ""
if ($StatsCsv -and (Test-Path $StatsCsv)) {
    $srows = Import-Csv $StatsCsv | Group-Object container
    $statsBlock = "<h2>Container resources</h2><table><tr><th>Container</th><th>Samples</th><th>CPU max</th><th>Mem max</th></tr>"
    foreach ($g in $srows) {
        $cpus = $g.Group | ForEach-Object { [double]($_.cpu_percent -replace '%','') }
        $mems = $g.Group | ForEach-Object { [double]($_.mem_percent -replace '%','') }
        $statsBlock += "<tr><td>$($g.Name)</td><td>$($g.Count)</td><td>$([math]::Round(($cpus|Measure -Maximum).Maximum,1))%</td><td>$([math]::Round(($mems|Measure -Maximum).Maximum,1))%</td></tr>"
    }
    $statsBlock += "</table><p><a href=`"$Stamp-docker-stats.html`">stats chart</a> · <code>$(Split-Path $StatsCsv -Leaf)</code></p>"
}

$integrityEsc = ($IntegrityText -replace '&','&amp;' -replace '<','&lt;' -replace '>','&gt;' -replace "`r?`n",'<br/>')

$html = @"
<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"/><meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>Perf dashboard $Stamp</title>
<style>
:root{--ok:#0d652d;--fail:#b00020;--border:#dde1e6}
body{font-family:system-ui,sans-serif;margin:0;background:#f8f9fb;line-height:1.5}
.wrap{max-width:1100px;margin:auto;padding:1.5rem}
h1{font-size:1.4rem} h2{font-size:1.05rem;margin-top:1.5rem}
table{border-collapse:collapse;width:100%;background:#fff;border:1px solid var(--border);border-radius:8px;overflow:hidden;margin:0.5rem 0}
th,td{border-bottom:1px solid var(--border);padding:0.55rem 0.7rem;text-align:left;font-size:0.9rem}
th{background:#eef1f4}
.ok{color:var(--ok);font-weight:700}.fail{color:var(--fail);font-weight:700}
.meta{color:#525252;font-size:0.9rem}
.box{background:#fff;border:1px solid var(--border);border-radius:8px;padding:1rem;margin:1rem 0;font-size:0.88rem}
iframe{width:100%;height:420px;border:1px solid var(--border);border-radius:8px;background:#fff}
</style></head>
<body><div class="wrap">
<h1>Performance dashboard <code>$Stamp</code></h1>
<p class="meta">API <code>$BaseUrl</code> · git <code>$GitRef</code> · fleet $FleetPairs tech×bay · CPU $CpuLimit · RAM $MemLimit</p>
<h2>Response semantics</h2>
<div class="box">
<strong>P2:</strong> exactly 1× <code>201</code>, (N−1)× <code>409 BOOKING_CONFLICT</code> on same slot.<br/>
<strong>P4:</strong> all <code>201</code>, one appointment <code>id</code> (idempotency replay).<br/>
<strong>WM-A:</strong> <code>409</code> = conflict or <code>RESOURCE_UNAVAILABLE</code>; overlap SQL must stay 0 rows.
</div>
<h2>Scenario summary</h2>
<table><thead><tr><th>Case</th><th>Gate</th><th>Metrics</th><th>Report</th></tr></thead>
<tbody>$scenarioTable</tbody></table>
$statsBlock
<h2>Data / index / cache audit</h2>
<div class="box">$integrityEsc</div>
<h2>Embedded P2 report</h2>
<iframe src="$Stamp-p2-hot-slot.html" title="P2"></iframe>
<h2>Embedded WM-A report</h2>
<iframe src="$Stamp-$wmSlug.html" title="wm-a"></iframe>
<p><a href="$Stamp-summary.md">Markdown summary</a></p>
</div></body></html>
"@

$html | Set-Content -Path $Out -Encoding UTF8
Copy-Item $Out (Join-Path $ReportsDir "index.html") -Force
return $Out