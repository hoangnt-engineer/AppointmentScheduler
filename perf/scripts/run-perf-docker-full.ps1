# Best-practice Docker perf: fixed CPU/RAM, WM-A/B/C suite, docker stats → HTML report.
param(
    [string]$CpuLimit = $env:PERF_CPU_LIMIT,
    [string]$MemLimit = $env:PERF_MEM_LIMIT,
    [string]$HostPort = $env:PERF_API_HOST_PORT,
    [int]$ExtraPairs = 250,
    [string]$P2Vus = "100",
    [int]$MaxVus = 150,
    [string]$StressHold = "3m",
    [switch]$SkipBuild
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "../..")
$ReportsDir = Join-Path $RepoRoot "perf/reports"
$Gradlew = Join-Path $RepoRoot "gradlew.bat"

. (Join-Path $PSScriptRoot "PerfDockerMonitor.ps1")

if (-not $CpuLimit) { $CpuLimit = "2.0" }
if (-not $MemLimit) { $MemLimit = "2g" }
if (-not $HostPort) { $HostPort = "8085" }

$env:PERF_CPU_LIMIT = $CpuLimit
$env:PERF_MEM_LIMIT = $MemLimit
$env:PERF_MEM_RESERVATION = $MemLimit
$env:PERF_API_HOST_PORT = $HostPort
$baseUrl = "http://localhost:$HostPort"
$env:K6_BASE_URL = $baseUrl

$stamp = [DateTimeOffset]::UtcNow.ToString("yyyyMMdd-HHmmss")
    $statsCsv = Join-Path $ReportsDir "$stamp-docker-stats.csv"
    # Align monitor path with suite stamp (set before suite so both match)
$statsHtml = Join-Path $ReportsDir "$stamp-docker-stats.html"
$masterIndex = Join-Path $ReportsDir "index-docker-full.html"
$gitRef = try { (git -C $RepoRoot rev-parse --short HEAD 2>$null) } catch { "n/a" }

Push-Location $RepoRoot
try {
    if (-not $SkipBuild) {
        Write-Host "Building bootJar..." -ForegroundColor Cyan
        & $Gradlew bootJar --no-daemon
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }

    Write-Host "Docker stack CPU=$CpuLimit RAM=$MemLimit API :$HostPort" -ForegroundColor Cyan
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
            exit 1
        }
    } while ($true)

    Write-Host "Docker stats monitor → $statsCsv" -ForegroundColor Cyan
    Start-PerfDockerMonitor -CsvPath $statsCsv -IntervalSec 5

    $suiteScript = Join-Path $PSScriptRoot "run-perf-suite.ps1"
    & $suiteScript -BaseUrl $baseUrl -ExtraPairs $ExtraPairs -P2Vus $P2Vus -MaxVus $MaxVus `
        -StressHold $StressHold -ReportStamp $stamp -SkipIndex
    $suiteExit = $LASTEXITCODE

    Stop-PerfDockerMonitor
    Write-DockerStatsHtml -CsvPath $statsCsv -HtmlPath $statsHtml -Title "Docker CPU/RAM — $stamp"

    & (Join-Path $PSScriptRoot "Write-PerfSummary.ps1") -Stamp $stamp -BaseUrl $baseUrl -GitRef $gitRef `
        -ExtraNotes "Docker full suite · CPU $CpuLimit · RAM $MemLimit"

    $integrityOut = (Get-Content -Raw "perf/sql/overlap-audit-exit.sql" | docker compose exec -T postgres psql -U appointmentscheduler -d appointmentscheduler 2>&1 | Out-String)
    $integrityOut += (Get-Content -Raw "perf/sql/data-integrity-audit.sql" | docker compose exec -T postgres psql -U appointmentscheduler -d appointmentscheduler 2>&1 | Out-String)

    $dashboard = & (Join-Path $PSScriptRoot "Write-PerfMasterHtml.ps1") -Stamp $stamp -BaseUrl $baseUrl -GitRef $gitRef `
        -CpuLimit $CpuLimit -MemLimit $MemLimit -FleetPairs ($ExtraPairs + 2) -IntegrityText $integrityOut -StatsCsv $statsCsv

    Copy-Item -Path $dashboard -Destination $masterIndex -Force

    Write-Host "Dashboard: $dashboard" -ForegroundColor Green
    $postStats = docker stats appointment-scheduler-app-perf appointment-scheduler-postgres --no-stream --format "{{.Name}}|{{.CPUPerc}}|{{.MemUsage}}|{{.MemPerc}}"
    if ((Get-Content $statsCsv | Measure-Object -Line).Lines -le 1) {
        $ts = [DateTimeOffset]::UtcNow.ToString("o")
        foreach ($row in $postStats) {
            $p = $row -split '\|'
            if ($p.Count -ge 4) { "$ts,$($p[0]),$($p[1]),$($p[2]),$($p[3])" | Add-Content $statsCsv }
        }
        Write-DockerStatsHtml -CsvPath $statsCsv -HtmlPath $statsHtml -Title "Docker CPU/RAM — $stamp"
    }
    docker stats appointment-scheduler-app-perf appointment-scheduler-postgres --no-stream
    exit $suiteExit
} finally {
    Stop-PerfDockerMonitor -ErrorAction SilentlyContinue
    Pop-Location
}