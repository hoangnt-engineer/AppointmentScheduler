# Ramp stress-max VUs until app-perf CPU or memory% exceed target (default 70%).
param(
    [string]$BaseUrl = "http://localhost:8085",
    [int[]]$VuSteps = @(150, 250, 350, 450, 550, 650, 750, 900, 1100),
    [string]$Hold = "90s",
    [double]$TargetPercent = 70,
    [int]$ExtraPairs = 250,
    [string]$Container = "appointment-scheduler-app-perf"
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
$ReportsDir = Join-Path $RepoRoot "perf/reports"
$K6 = if (Get-Command k6 -ErrorAction SilentlyContinue) { "k6" } else { "C:\Program Files\k6\k6.exe" }
. (Join-Path $PSScriptRoot "PerfScriptCommon.ps1")
. (Join-Path $PSScriptRoot "PerfDockerMonitor.ps1")

Assert-LocalK6BaseUrl $BaseUrl
$env:K6_BASE_URL = $BaseUrl
Remove-Item Env:K6_VUS, Env:K6_DURATION -ErrorAction SilentlyContinue

$stamp = [DateTimeOffset]::UtcNow.ToString("yyyyMMdd-HHmmss")
$statsCsv = Join-Path $ReportsDir "$stamp-resource-ramp.csv"
$indexHtml = Join-Path $ReportsDir "index-resource-$stamp.html"

function Get-MaxResourceFromCsv {
    param([string]$Path, [string]$Name)
    if (-not (Test-Path $Path)) { return @{ Cpu = 0; Mem = 0 } }
    $rows = Import-Csv $Path | Where-Object { $_.container -eq $Name }
    $cpus = $rows | ForEach-Object { [double]($_.cpu_percent -replace '%','') }
    $mems = $rows | ForEach-Object { [double]($_.mem_percent -replace '%','') }
    @{
        Cpu = if ($cpus) { ($cpus | Measure-Object -Maximum).Maximum } else { 0 }
        Mem = if ($mems) { ($mems | Measure-Object -Maximum).Maximum } else { 0 }
    }
}

& (Join-Path $PSScriptRoot "Invoke-PerfPrep.ps1") -Force -ExtraPairs $ExtraPairs

Push-Location $RepoRoot
try {
    $rows = @()
    $crossedAt = $null
    $lastUnder = $null

    foreach ($vus in $VuSteps) {
        if (Test-Path $statsCsv) { Remove-Item $statsCsv -Force }
        Start-PerfDockerMonitor -Containers @($Container) -CsvPath $statsCsv -IntervalSec 3
        Start-Sleep -Seconds 2

        $env:RUN_ID = [string]([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds() + $vus)
        Write-Host "=== stress $vus VU, hold=$Hold ===" -ForegroundColor Yellow
        & $K6 run -e "K6_MAX_VUS=$vus" -e "K6_STRESS_HOLD=$Hold" -e "K6_CEILING_PROBE=1" `
            -e "PERF_REPORT_STAMP=$stamp-r$vus" "perf/k6/scenarios/stress-max-local.js"
        $k6Exit = $LASTEXITCODE

        Stop-PerfDockerMonitor
        Start-Sleep -Seconds 1
        $peak = Get-MaxResourceFromCsv -Path $statsCsv -Name $Container
        $breach = ($peak.Cpu -ge $TargetPercent) -or ($peak.Mem -ge $TargetPercent)
        $row = [pscustomobject]@{ VUs = $vus; CpuMax = [math]::Round($peak.Cpu, 1); MemMax = [math]::Round($peak.Mem, 1); Breach = $breach; K6Exit = $k6Exit }
        $rows += $row
        Write-Host ("  peak CPU={0}% MEM={1}% breach={2}" -f $row.CpuMax, $row.MemMax, $row.Breach)

        if (-not $breach) { $lastUnder = $vus }
        else { $crossedAt = $vus; break }
    }

    Invoke-OverlapAudit $RepoRoot

    $table = ($rows | ForEach-Object {
        "<tr><td>$($_.VUs)</td><td>$($_.CpuMax)%</td><td>$($_.MemMax)%</td><td>$($_.Breach)</td><td>$($_.K6Exit)</td></tr>"
    }) -join "`n"

    @"
<!DOCTYPE html><html><head><meta charset="utf-8"/><title>Resource ramp $stamp</title>
<style>body{font-family:system-ui;margin:2rem} table{border-collapse:collapse} td,th{border:1px solid #ccc;padding:8px}</style></head>
<body>
<h1>Load until CPU or RAM &gt; $TargetPercent%</h1>
<p>Container <code>$Container</code> · API <code>$BaseUrl</code> · hold $Hold per step</p>
<p>Last step under target: <strong>$lastUnder</strong> VU · First over: <strong>$crossedAt</strong></p>
<table><tr><th>VUs</th><th>CPU max</th><th>MEM max</th><th>&gt;$TargetPercent%</th><th>k6</th></tr>
$table</table>
<p>CSV samples: <code>$stamp-resource-ramp.csv</code> (last step)</p>
</body></html>
"@ | Set-Content -Path $indexHtml -Encoding UTF8

    Write-Host "Report: $indexHtml" -ForegroundColor Green
    docker stats $Container --no-stream
} finally {
    Stop-PerfDockerMonitor -ErrorAction SilentlyContinue
    Pop-Location
}