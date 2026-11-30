$dir = $PSScriptRoot
$tasksMd = Get-Content (Join-Path $dir 'tasks.md') -Raw
$done = @{}
foreach ($line in ($tasksMd -split "`n")) {
  if ($line -match '^- \[([ x])\] (T\d{3,4})\b') {
    $done[$Matches[2]] = ($Matches[1] -eq 'x')
  }
}

function Expand-TaskIds([string]$spec) {
  $ids = [System.Collections.Generic.List[string]]::new()
  foreach ($part in ($spec -split ',')) {
    $part = $part.Trim()
    if ($part -match '^T(\d{3,4})-T(\d{3,4})$') {
      $from = [int]$Matches[1]
      $to = [int]$Matches[2]
      if ($to -lt $from) { $tmp = $from; $from = $to; $to = $tmp }
      for ($n = $from; $n -le $to; $n++) {
        if ($n -eq 97) { continue }
        $ids.Add(('T{0:D3}' -f $n))
      }
    } elseif ($part -match '^T\d{3,4}$') {
      $ids.Add($part)
    }
  }
  return $ids | Select-Object -Unique
}

function Expand-PrereqSeqs([string]$spec) {
  if ([string]::IsNullOrWhiteSpace($spec)) { return @() }
  $out = [System.Collections.Generic.List[string]]::new()
  foreach ($part in ($spec -split ',')) {
    $part = $part.Trim()
    if ($part -match '^(\d{3})-(\d{3})$') {
      for ($n = [int]$Matches[1]; $n -le [int]$Matches[2]; $n++) {
        $out.Add(('{0:D3}' -f $n))
      }
    } elseif ($part -match '^(\d{3}[a-z]?)$') {
      $out.Add($part)
    } elseif ($part -match '^\d{3}$') {
      $out.Add($part)
    }
  }
  return $out
}

$queue = Get-Content (Join-Path $dir '_sequence-queue.json') -Raw | ConvertFrom-Json
$rows = [System.Collections.Generic.List[object]]::new()
$seqComplete = @{}

foreach ($item in ($queue | Sort-Object { $_.order })) {
  $taskIds = Expand-TaskIds $item.tasks
  $doneCount = 0
  $openIds = [System.Collections.Generic.List[string]]::new()
  foreach ($id in $taskIds) {
    if ($done.ContainsKey($id) -and $done[$id]) { $doneCount++ }
    else { $openIds.Add($id) }
  }
  $isComplete = ($taskIds.Count -gt 0) -and ($doneCount -eq $taskIds.Count)
  $seqComplete[$item.seq] = $isComplete

  $prereqIds = Expand-PrereqSeqs $item.prereqs
  $prereqsMet = $true
  $blockedBy = @()
  if ($prereqIds.Count -eq 0 -and [string]::IsNullOrWhiteSpace($item.prereqs)) {
    $prereqsMet = $true
  } elseif ($prereqIds.Count -eq 0) {
    $prereqsMet = $true
  } else {
    foreach ($p in $prereqIds) {
      $key = $p
      if ($p -match '^\d{3}$') {
        $matchSeq = $queue | Where-Object { $_.seq -eq $p } | Select-Object -First 1
        if (-not $matchSeq) {
          $matchSeq = $queue | Where-Object { $_.seq -like "$p*" } | Select-Object -First 1
          if ($matchSeq) { $key = $matchSeq.seq }
        }
      }
      if (-not $seqComplete.ContainsKey($key)) {
        $seqRow = $queue | Where-Object { $_.seq -eq $key } | Select-Object -First 1
        if ($seqRow) { $key = $seqRow.seq }
      }
      $met = $false
      if ($seqComplete.ContainsKey($key)) { $met = $seqComplete[$key] }
      else {
        $alt = $queue | Where-Object { $_.seq -eq $p } | Select-Object -First 1
        if ($alt) { $met = $seqComplete[$alt.seq] }
      }
      if (-not $met) {
        $prereqsMet = $false
        $blockedBy += $p
      }
    }
  }

  $status = if ($isComplete) { 'done' }
    elseif (-not $prereqsMet) { 'blocked' }
    else { 'ready' }

  $rows.Add([pscustomobject]@{
    order = $item.order
    seq = $item.seq
    session = $item.session
    track = $item.track
    taskIds = @($taskIds)
    openTaskIds = @($openIds)
    prereqs = $item.prereqs
    slices = $item.slices
    verify = $item.verify
    keyloop = [bool]$item.keyloop
    note = $item.note
    status = $status
    blockedBy = @($blockedBy)
    progress = if ($taskIds.Count -eq 0) { 0 } else { [math]::Round(100.0 * $doneCount / $taskIds.Count, 0) }
  })
}

$next = $rows | Where-Object { $_.status -eq 'ready' } | Sort-Object order | Select-Object -First 1
$payload = @{
  generated = (Get-Date).ToUniversalTime().ToString('yyyy-MM-ddTHH:mm:ssZ')
  tasksDone = ($done.Keys | Where-Object { $done[$_] }).Count
  keyloopDone = ($rows | Where-Object { $_.keyloop -and $_.status -eq 'done' }).Count
  keyloopTotal = ($rows | Where-Object { $_.keyloop }).Count
  next = $next
  rows = $rows
}
$jsonPath = Join-Path $dir '_sequence-board-data.json'
$payload | ConvertTo-Json -Depth 8 | Set-Content $jsonPath -Encoding utf8

$htmlPath = Join-Path $dir 'sequence-board.html'
if (Test-Path $htmlPath) {
  $html = Get-Content $htmlPath -Raw
  $json = Get-Content $jsonPath -Raw
  $pattern = '(?s)(<script id="sequence-data" type="application/json">).*?(</script>)'
  $replacement = "`${1}`n$json`n  `${2}"
  $html = [regex]::Replace($html, $pattern, $replacement)
  Set-Content $htmlPath $html -Encoding utf8 -NoNewline
}

Write-Host "Sequence rows: $($rows.Count); next: $($next.seq) $($next.session)"