# Run P2 hot-slot k6 scenario then DB overlap audit (exit 1 on failure).
param(
    [string]$BaseUrl = $env:K6_BASE_URL,
    [string]$Vus = $env:K6_VUS,
    [switch]$SkipPrep
)

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "PerfScriptCommon.ps1")
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
$Scenario = Join-Path $RepoRoot "perf/k6/scenarios/p2-hot-slot.js"

if (-not $BaseUrl) { $BaseUrl = "http://localhost:8080" }
Assert-LocalK6BaseUrl $BaseUrl
$env:K6_BASE_URL = $BaseUrl
if ($Vus) { $env:K6_P2_VUS = $Vus }
Remove-Item Env:K6_VUS -ErrorAction SilentlyContinue
if (-not $env:RUN_ID) { $env:RUN_ID = [string][DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds() }

& (Join-Path $PSScriptRoot "Invoke-PerfPrep.ps1") -SkipPrep:$SkipPrep -Force -Force

Push-Location $RepoRoot
try {
    k6 run $Scenario
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    Invoke-OverlapAudit $RepoRoot
    Write-Host "P2 + overlap audit OK."
} finally {
    Pop-Location
}