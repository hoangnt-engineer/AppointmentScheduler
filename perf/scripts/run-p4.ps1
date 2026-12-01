param(
    [string]$BaseUrl = $env:K6_BASE_URL,
    [string]$Vus = $env:K6_VUS,
    [switch]$SkipPrep
)

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "PerfScriptCommon.ps1")
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
$Scenario = Join-Path $RepoRoot "perf/k6/scenarios/p4-idempotency.js"

if (-not $BaseUrl) { $BaseUrl = "http://localhost:8080" }
Assert-LocalK6BaseUrl $BaseUrl
$env:K6_BASE_URL = $BaseUrl
if ($Vus) { $env:K6_VUS = $Vus }
if (-not $env:RUN_ID) { $env:RUN_ID = [string][DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds() }

& (Join-Path $PSScriptRoot "Invoke-PerfPrep.ps1") -SkipPrep:$SkipPrep -Force -Force

Push-Location $RepoRoot
try {
    k6 run $Scenario
    exit $LASTEXITCODE
} finally {
    Pop-Location
}