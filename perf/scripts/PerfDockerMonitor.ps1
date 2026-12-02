# Sample docker stats for app-perf and postgres during k6.
$script:PerfMonitorProc = $null
$script:PerfMonitorStopFile = $null
$script:PerfMonitorHelper = $null

function Start-PerfDockerMonitor {
    param(
        [string[]]$Containers = @("appointment-scheduler-app-perf", "appointment-scheduler-postgres"),
        [string]$CsvPath,
        [int]$IntervalSec = 5
    )
    Stop-PerfDockerMonitor -ErrorAction SilentlyContinue | Out-Null
    $dir = Split-Path $CsvPath -Parent
    if (-not (Test-Path $dir)) { New-Item -ItemType Directory -Force -Path $dir | Out-Null }
    "timestamp_utc,container,cpu_percent,mem_usage,mem_percent" | Set-Content -Path $CsvPath -Encoding UTF8

    $script:PerfMonitorStopFile = "$CsvPath.stop"
    if (Test-Path $script:PerfMonitorStopFile) { Remove-Item $script:PerfMonitorStopFile -Force }

    $names = ($Containers -join ",")
    $stopFile = $script:PerfMonitorStopFile
    $helper = Join-Path $env:TEMP "perf-docker-monitor-$([Guid]::NewGuid().ToString('n')).ps1"
    @"
`$stop = '$stopFile'
`$file = '$CsvPath'
`$list = '$names' -split ','
`$sec = $IntervalSec
while (-not (Test-Path `$stop)) {
  `$ts = [DateTimeOffset]::UtcNow.ToString('o')
  foreach (`$c in `$list) {
    `$line = docker stats `$c --no-stream --format '{{.Name}},{{.CPUPerc}},{{.MemUsage}},{{.MemPerc}}' 2>`$null
    if (`$line) { "`$ts,`$line" | Add-Content -Path `$file -Encoding UTF8 }
  }
  Start-Sleep -Seconds `$sec
}
"@ | Set-Content -Path $helper -Encoding UTF8
    $script:PerfMonitorProc = Start-Process -FilePath "powershell.exe" -ArgumentList "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", $helper `
        -WindowStyle Hidden -PassThru
}

function Stop-PerfDockerMonitor {
    if ($script:PerfMonitorStopFile) {
        New-Item -ItemType File -Path $script:PerfMonitorStopFile -Force | Out-Null
    }
    if ($script:PerfMonitorProc -and -not $script:PerfMonitorProc.HasExited) {
        $script:PerfMonitorProc | Wait-Process -Timeout 25 -ErrorAction SilentlyContinue
        if (-not $script:PerfMonitorProc.HasExited) { $script:PerfMonitorProc.Kill() }
    }
    $script:PerfMonitorProc = $null
}

function Write-DockerStatsHtml {
    param([string]$CsvPath, [string]$HtmlPath, [string]$Title)
    if (-not (Test-Path $CsvPath)) {
        "<!DOCTYPE html><html><body><p>No stats</p></body></html>" | Set-Content $HtmlPath
        return
    }
    $rows = Import-Csv $CsvPath
    $byContainer = $rows | Group-Object container
    $summary = foreach ($g in $byContainer) {
        $cpus = $g.Group | ForEach-Object { [double]($_.cpu_percent -replace '%','') }
        $mems = $g.Group | ForEach-Object {
            if ($_.mem_usage -match '^([\d.]+)MiB') { [double]$Matches[1] }
            elseif ($_.mem_usage -match '^([\d.]+)GiB') { [double]$Matches[1] * 1024 }
            else { 0 }
        }
        [pscustomobject]@{
            Container = $g.Name
            Samples   = $g.Count
            CpuAvg    = [math]::Round(($cpus | Measure-Object -Average).Average, 1)
            CpuMax    = [math]::Round(($cpus | Measure-Object -Maximum).Maximum, 1)
            MemMiBAvg = [math]::Round(($mems | Measure-Object -Average).Average, 1)
            MemMiBMax = [math]::Round(($mems | Measure-Object -Maximum).Maximum, 1)
        }
    }
    $tableRows = ($summary | ForEach-Object {
        "<tr><td>$($_.Container)</td><td>$($_.Samples)</td><td>$($_.CpuAvg)%</td><td>$($_.CpuMax)%</td><td>$($_.MemMiBAvg)</td><td>$($_.MemMiBMax)</td></tr>"
    }) -join "`n"
    $recent = $rows | Select-Object -Last 40
    $detail = ($recent | ForEach-Object {
        "<tr><td>$($_.timestamp_utc)</td><td>$($_.container)</td><td>$($_.cpu_percent)</td><td>$($_.mem_usage)</td><td>$($_.mem_percent)</td></tr>"
    }) -join "`n"
@"
<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"/><title>$Title</title>
<style>body{font-family:system-ui,sans-serif;margin:1.5rem} table{border-collapse:collapse;width:100%} td,th{border:1px solid #ccc;padding:6px} th{background:#f4f4f4}</style></head>
<body>
<h1>$Title</h1>
<h2>Summary</h2>
<table><thead><tr><th>Container</th><th>Samples</th><th>CPU avg</th><th>CPU max</th><th>Mem MiB avg</th><th>Mem MiB max</th></tr></thead>
<tbody>$tableRows</tbody></table>
<h2>Recent samples</h2>
<table><thead><tr><th>Time (UTC)</th><th>Container</th><th>CPU</th><th>Mem</th><th>Mem%</th></tr></thead>
<tbody>$detail</tbody></table>
</body></html>
"@ | Set-Content -Path $HtmlPath -Encoding UTF8
}