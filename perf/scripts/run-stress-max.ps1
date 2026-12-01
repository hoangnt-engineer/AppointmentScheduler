# Max local stress: WM-A mix + overlap audit.
param(
    [string]$BaseUrl = $env:K6_BASE_URL,
    [int]$MaxVus = 0,
    [int]$PeakRps = 0,
    [switch]$SkipPrep
)

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "PerfScriptCommon.ps1")
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
$Scenario = Join-Path $RepoRoot "perf/k6/scenarios/stress-max-local.js"

if (-not $BaseUrl) { $BaseUrl = "http://localhost:8080" }
Assert-LocalK6BaseUrl $BaseUrl
$env:K6_BASE_URL = $BaseUrl
if ($MaxVus -gt 0) { $env:K6_MAX_VUS = [string]$MaxVus }
if ($PeakRps -gt 0) { $env:K6_PEAK_RPS = [string]$PeakRps }
if (-not $env:RUN_ID) { $env:RUN_ID = [string][DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds() }

Remove-Item Env:K6_VUS -ErrorAction SilentlyContinue

$mv = if ($env:K6_MAX_VUS) { $env:K6_MAX_VUS } else { "100" }
$pr = if ($env:K6_PEAK_RPS) { $env:K6_PEAK_RPS } else { "50" }
Write-Host "Stress: K6_MAX_VUS=$mv K6_PEAK_RPS=$pr"

if ($SkipPrep) {
    Write-Warning "SkipPrep: stress-max measures FR-009 overlap only, not WM-A fleet capacity (run prep for 26x26 sustained auto-assign)."
}

& (Join-Path $PSScriptRoot "Invoke-PerfPrep.ps1") -SkipPrep:$SkipPrep -Force -Force

Push-Location $RepoRoot
try {
    k6 run $Scenario
    $k6Exit = $LASTEXITCODE

    Invoke-OverlapAudit $RepoRoot
    exit $k6Exit
} finally {
    Pop-Location
}