$tasksMd = Get-Content (Join-Path $PSScriptRoot 'tasks.md') -Raw
$phases = @(
  @{ id='p0'; title='Phase 0: SDLC Gates'; taskFrom='T086'; taskTo='T115' },
  @{ id='p1'; title='Phase 1: Setup'; taskFrom='T001'; taskTo='T008' },
  @{ id='p2'; title='Phase 2: Foundation'; taskFrom='T009'; taskTo='T025' },
  @{ id='p3'; title='Phase 3: US1 Book'; taskFrom='T026'; taskTo='T041' },
  # T116 AuthJwtIT is US1 test — mapped in $phaseMap below
  @{ id='p4'; title='Phase 4: US2 Availability'; taskFrom='T042'; taskTo='T049' },
  @{ id='p5'; title='Phase 5: US3 Deliverables'; taskFrom='T050'; taskTo='T057' },
  @{ id='p6'; title='Phase 6: Polish'; taskFrom='T058'; taskTo='T061' },
  @{ id='p7'; title='Phase 7: US6 Cancel'; taskFrom='T062'; taskTo='T068' },
  @{ id='p8'; title='Phase 8: US7 Reschedule'; taskFrom='T069'; taskTo='T075' },
  @{ id='p9'; title='Phase 9: Quality'; taskFrom='T079'; taskTo='T085' },
  @{ id='p10'; title='Phase 10: Discovery'; taskFrom='T087'; taskTo='T089' },
  @{ id='p10b'; title='Phase 10: Discovery IMPL'; taskFrom='T106'; taskTo='T107' },
  @{ id='p11'; title='Phase 11: P4 hardening TEST'; taskFrom='T090'; taskTo='T094' },
  @{ id='p11b'; title='Phase 11: Cancel idempotency IMPL'; taskFrom='T108'; taskTo='T108' },
  @{ id='p12'; title='Phase 12: Backlog'; taskFrom='T095'; taskTo='T096' },
  @{ id='p13'; title='Phase 13: Shop realism'; taskFrom='T099'; taskTo='T105' }
)
$phaseMap = @{}
foreach ($p in $phases) {
  $from = [int]$p.taskFrom.Substring(1)
  $to = [int]$p.taskTo.Substring(1)
  for ($n = $from; $n -le $to; $n++) {
    if ($n -eq 97) { continue }
    $phaseMap[('T{0:D3}' -f $n)] = $p.id
  }
}
foreach ($id in @('T098','T109','T110','T111')) { $phaseMap[$id] = if ($id -eq 'T111') { 'p10' } else { 'p12' } }
$phaseMap['T104'] = 'p13'
$phaseMap['T112'] = 'p2'
$phaseMap['T113'] = 'p3'
$phaseMap['T114'] = 'p4'
$phaseMap['T115'] = 'p0'
$phaseMap['T076'] = 'p5'
$phaseMap['T077'] = 'p3'
$phaseMap['T078'] = 'p3'
$phaseMap['T116'] = 'p3'
$phaseMap['T117'] = 'p2'
$phaseMap['T118'] = 'p1'
$phaseMap['T119'] = 'p14'
$phaseMap['T120'] = 'p14'
$phaseMap['T100'] = 'p13'
$phaseMap['T101'] = 'p13'
$phaseMap['T102'] = 'p13'
$phaseMap['T103'] = 'p13'
$tasks = [System.Collections.Generic.List[object]]::new()
foreach ($line in ($tasksMd -split "`n")) {
  if ($line -match '^- \[[ x]\] (T\d{3,4})\s+(.*)$') {
    $id = $Matches[1]
    $rest = $Matches[2].Trim()
    $parallel = $rest -match '\[P\]'
    $story = $null
    if ($line -match '\[US(\d)\]') { $story = 'US' + $Matches[1] }
    $text = $rest -replace '\[(INFRA|IMPL|TEST|VERIFY|DOC|GATE)\]\s*', '' -replace '\[P\]\s*', '' -replace '\[US\d\]\s*', ''
    $phase = $phaseMap[$id]
    if (-not $phase) { Write-Error "No phase for $id"; continue }
    $tasks.Add([pscustomobject]@{ id=$id; phase=$phase; p=[bool]$parallel; story=$story; text=$text.Trim() })
  }
}
$out = @{ phases = $phases; tasks = $tasks }
$jsonPath = Join-Path $PSScriptRoot '_task-board-data.json'
$out | ConvertTo-Json -Depth 6 | Set-Content $jsonPath -Encoding utf8
Write-Host "Tasks: $($tasks.Count)"