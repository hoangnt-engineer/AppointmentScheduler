#!/usr/bin/env pwsh
# Quality loop: state machine + pick/advance + run-until-all-tasks-done (max 3 review rounds).

[CmdletBinding()]
param(
    [switch]$Init,
    [switch]$Status,
    [switch]$Json,
    [string]$SetPhase,
    [int]$IncrementCycle = 0,
    [switch]$PickNext,
    [string]$PickSeq,
    [string[]]$PickTaskIds,
    [string]$ReviewVerdict,
    [string[]]$MustFixItems,
    [switch]$AfterFixClean,
    [switch]$AfterFixMustFixRemain,
    [string]$ConvergeOutcome,
    [switch]$Sync,
    [Alias('Run')]
    [switch]$Orchestrate,
    [switch]$UntilDone,
    [int]$MaxReviewRounds = 3,
    [switch]$Help
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot/common.ps1"

if ($Help) {
    Write-Output @"
quality-loop.ps1 - implement -> review -> fix -> converge until all tasks [x]

State:
  -Init                    Create state.json (phase=pick)
  -Status [-Json]           Phase, picked, review round, task suggestions
  -SetPhase <name>          Set phase manually
  -IncrementCycle           Bump cycle counter (stops at max_cycles -> blocked)

Picking & transitions:
  -PickNext [-PickSeq 005] [-PickTaskIds T012,...]
  -Sync                     implement->review when picked tasks are [x]
  -ReviewVerdict Ship|MustFix [-MustFixItems ...]
  -AfterFixClean|-AfterFixMustFixRemain   fix->review (<=max_rounds) or converge/blocked
  -ConvergeOutcome tasks_appended|converged

Orchestration:
  -Orchestrate (alias -Run) [-UntilDone] [-MaxReviewRounds 3] [-Json]
      One agent step per invocation (pick is automatic).
      -UntilDone: repeat mechanical pick steps only; stop when agent work needed.
      Agent: loop -Run -UntilDone -Json until status=done|blocked|agent_required stops.
"@
    exit 0
}

$repoRoot = (Get-RepoRoot)
$stateDir = Join-Path $repoRoot '.specify/quality-loop'
$statePath = Join-Path $stateDir 'state.json'
$examplePath = Join-Path $stateDir 'state.example.json'

function Get-QualityLoopState {
    if (-not (Test-Path $statePath)) {
        throw "Missing $statePath. Run: .\.specify\scripts\powershell\quality-loop.ps1 -Init"
    }
    Get-Content -Raw $statePath | ConvertFrom-Json
}

function Save-QualityLoopState($state) {
    if (-not (Test-Path $stateDir)) {
        New-Item -ItemType Directory -Path $stateDir -Force | Out-Null
    }
    $state.updated_at = (Get-Date).ToUniversalTime().ToString('o')
    $state | ConvertTo-Json -Depth 12 | Set-Content -Encoding utf8 $statePath
}

function Add-History($state, [string]$event) {
    if (-not $state.history) { $state.history = @() }
    $state.history += [PSCustomObject]@{
        at    = (Get-Date).ToUniversalTime().ToString('o')
        event = $event
    }
}

function Get-TasksFilePath {
    $paths = Get-FeaturePathsEnv
    Join-Path $paths.FEATURE_DIR 'tasks.md'
}

function Get-UncheckedTaskIds([string]$tasksFile) {
    if (-not (Test-Path $tasksFile)) { return @() }
    $ids = [System.Collections.Generic.List[string]]::new()
    foreach ($line in Get-Content $tasksFile) {
        if ($line -match '^- \[ \] (T\d{3,4})\b') {
            $ids.Add($Matches[1]) | Out-Null
        }
    }
    return $ids
}

function Test-TaskDone([string]$tasksFile, [string]$taskId) {
    if (-not (Test-Path $tasksFile)) { return $false }
    foreach ($line in Get-Content $tasksFile) {
        if ($line -match ('^- \[x\] ' + [regex]::Escape($taskId) + '\b')) { return $true }
    }
    return $false
}

function Test-AllTasksDone {
    $open = Get-UncheckedTaskIds (Get-TasksFilePath)
    return $open.Count -eq 0
}

function Test-PickedBatchOpen($state) {
    $picked = @($state.picked.task_ids | Where-Object { $_ })
    if ($picked.Count -eq 0) { return $false }
    $tasksFile = Get-TasksFilePath
    foreach ($id in $picked) {
        if (-not (Test-TaskDone $tasksFile $id)) { return $true }
    }
    return $false
}

function Sync-ImplementToReviewIfReady {
    $state = Get-QualityLoopState
    if ($state.phase -ne 'implement') { return $state }
    $picked = @($state.picked.task_ids | Where-Object { $_ })
    if ($picked.Count -eq 0) { return $state }
    $tasksFile = Get-TasksFilePath
    $allDone = $true
    foreach ($id in $picked) {
        if (-not (Test-TaskDone $tasksFile $id)) { $allDone = $false; break }
    }
    if ($allDone) {
        $state.phase = 'review'
        $state.review.round = 0
        Add-History $state 'auto:implement->review'
        Save-QualityLoopState $state
    }
    return $state
}

function Get-FeatureDirFull {
    $paths = Get-FeaturePathsEnv
    $paths.FEATURE_DIR
}

function Invoke-RegenSequenceBoard {
    $featureDir = Get-FeatureDirFull
    $gen = Join-Path $featureDir '_gen_sequence_board.ps1'
    if (Test-Path $gen) {
        & $gen | Out-Null
    }
}

function Pick-NextSession {
    param(
        [string]$Seq,
        [string[]]$TaskIds
    )

    $state = Get-QualityLoopState
    Invoke-RegenSequenceBoard
    $featureDir = Get-FeatureDirFull
    $boardPath = Join-Path $featureDir '_sequence-board-data.json'

    if ($TaskIds -and $TaskIds.Count -gt 0) {
        $state.picked.task_ids = @($TaskIds)
        $state.picked.session_label = if ($Seq) { "seq-$Seq" } else { 'manual' }
        $state.picked.track = 'MIXED'
        $state.picked.source = 'args'
    }
    elseif ($Seq) {
        $data = Get-Content $boardPath -Raw | ConvertFrom-Json
        $row = $data.rows | Where-Object { $_.seq -eq $Seq } | Select-Object -First 1
        if (-not $row) { throw "Unknown seq=$Seq in _sequence-board-data.json" }
        $state.picked.task_ids = @($row.openTaskIds)
        if ($state.picked.task_ids.Count -eq 0) { $state.picked.task_ids = @($row.taskIds) }
        $state.picked.session_label = $row.session
        $state.picked.track = $row.track
        $state.picked.source = "seq:$($row.seq)"
    }
    else {
        $data = Get-Content $boardPath -Raw | ConvertFrom-Json
        $next = $data.next
        if (-not $next) {
            if (Test-AllTasksDone) {
                $state.phase = 'done'
                Add-History $state 'auto:all_tasks_done'
                Save-QualityLoopState $state
                return $state
            }
            throw 'No next sequence row and tasks remain open. Check tasks.md / _sequence-queue.json.'
        }
        $state.picked.task_ids = @($next.openTaskIds)
        if ($state.picked.task_ids.Count -eq 0) { $state.picked.task_ids = @($next.taskIds) }
        $state.picked.session_label = $next.session
        $state.picked.track = $next.track
        $state.picked.source = "seq:$($next.seq)"
    }

    $state.phase = 'implement'
    Add-History $state ('pick:' + ($state.picked.task_ids -join ','))
    Save-QualityLoopState $state
    return $state
}

function Get-AgentCommandForPhase([string]$phase) {
    switch ($phase) {
        'implement' { return '/speckit-loop-implement' }
        'review' { return '/speckit-loop-review' }
        'fix' { return '/speckit-loop-fix' }
        'converge' { return '/speckit-loop-converge' }
        default { return '/speckit-quality-loop' }
    }
}

function Invoke-RunStep {
    $state = Get-QualityLoopState
    $state.review.max_rounds = $MaxReviewRounds
    Save-QualityLoopState $state

    Sync-ImplementToReviewIfReady | Out-Null
    $state = Get-QualityLoopState

    if (Test-AllTasksDone) {
        $state.phase = 'done'
        Add-History $state 'auto:all_tasks_done'
        Save-QualityLoopState $state
        return [PSCustomObject]@{
            status            = 'done'
            phase             = 'done'
            message           = 'All tasks.md items are [x].'
            agent_command     = $null
            continue_in_agent = $false
            state             = $state
        }
    }

    if ($state.phase -eq 'blocked' -or $state.phase -eq 'done') {
        return [PSCustomObject]@{
            status            = $state.phase
            phase             = $state.phase
            message           = "Stopped: phase=$($state.phase)"
            agent_command     = $null
            continue_in_agent = $false
            state             = $state
        }
    }

    if ($state.phase -eq 'idle' -or $state.phase -eq 'pick') {
        Pick-NextSession | Out-Null
        $state = Get-QualityLoopState
    }

    $cmd = Get-AgentCommandForPhase $state.phase
    $tasksFile = Get-TasksFilePath
    $openCount = (Get-UncheckedTaskIds $tasksFile).Count

    return [PSCustomObject]@{
        status              = 'agent_required'
        phase               = $state.phase
        agent_command       = $cmd
        picked_task_ids     = @($state.picked.task_ids)
        session_label       = $state.picked.session_label
        track               = $state.picked.track
        review_round        = [int]$state.review.round
        max_review_rounds   = [int]$state.review.max_rounds
        cycle               = [int]$state.cycle
        open_task_count     = $openCount
        continue_in_agent   = $true
        handoff             = "HANDOFF: phase=$($state.phase) | run $cmd | tasks=$($state.picked.task_ids -join ',') | review_round=$($state.review.round)/$($state.review.max_rounds)"
        state_path          = $statePath
        message             = "Run $cmd for phase $($state.phase), then transition state and call -Run again (or use /speckit-quality-loop run in one chat)."
        state               = $state
    }
}

# --- handlers ---

if ($Init) {
    if (-not (Test-Path $stateDir)) {
        New-Item -ItemType Directory -Path $stateDir -Force | Out-Null
    }
    $paths = Get-FeaturePathsEnv
    $template = Get-Content -Raw $examplePath | ConvertFrom-Json
    $rel = $paths.FEATURE_DIR -replace [regex]::Escape($repoRoot + [IO.Path]::DirectorySeparatorChar), '' -replace '\\', '/'
    $template.feature_dir = if ($rel) { $rel } else { $paths.FEATURE_DIR }
    $template.phase = 'pick'
    $template.review.max_rounds = $MaxReviewRounds
    Save-QualityLoopState $template
    if ($Json) { $template | ConvertTo-Json -Depth 12 } else { Write-Output "Initialized $statePath (phase=pick)" }
    exit 0
}

if ($SetPhase) {
    if ($SetPhase -notin @('idle', 'pick', 'implement', 'review', 'fix', 'converge', 'done', 'blocked')) {
        throw "Invalid -SetPhase '$SetPhase'"
    }
    $state = Get-QualityLoopState
    $state.phase = $SetPhase
    Add-History $state "phase:$SetPhase"
    if ($SetPhase -eq 'implement') { $state.review.round = 0 }
    Save-QualityLoopState $state
    if ($Json) { $state | ConvertTo-Json -Depth 12 } else { Write-Output "phase=$SetPhase" }
    exit 0
}

if ($IncrementCycle -gt 0) {
    $state = Get-QualityLoopState
    $state.cycle = [int]$state.cycle + 1
    $state.limits.cycles_completed = [int]$state.limits.cycles_completed + 1
    if ($state.limits.cycles_completed -ge $state.limits.max_cycles) {
        $state.phase = 'blocked'
        Add-History $state 'limit:max_cycles'
    }
    Save-QualityLoopState $state
    if ($Json) { $state | ConvertTo-Json -Depth 12 }
    exit 0
}

if ($PickNext -or $PickSeq -or ($PickTaskIds -and $PickTaskIds.Count -gt 0)) {
    $s = Pick-NextSession -Seq $PickSeq -TaskIds $PickTaskIds
    if ($Json) { $s | ConvertTo-Json -Depth 12 } else { Write-Output "picked=$($s.picked.task_ids -join ',') phase=$($s.phase)" }
    exit 0
}

if ($Sync) {
    $s = Sync-ImplementToReviewIfReady
    if ($Json) { $s | ConvertTo-Json -Depth 12 } else { Write-Output "phase=$($s.phase)" }
    exit 0
}

if ($ReviewVerdict) {
    if ($ReviewVerdict -notin @('Ship', 'MustFix')) { throw "Invalid -ReviewVerdict '$ReviewVerdict'" }
    $state = Get-QualityLoopState
    $state.review.last_verdict = $ReviewVerdict
    if ($ReviewVerdict -eq 'Ship') {
        $state.review.open_must_fix = @()
        if ($state.phase -eq 'implement' -and (Test-PickedBatchOpen $state)) {
            Add-History $state 'review:ship-keep-implement'
        }
        else {
            $state.phase = 'converge'
            Add-History $state 'review:ship->converge'
        }
    }
    else {
        $state.phase = 'fix'
        $state.review.open_must_fix = @($MustFixItems)
        Add-History $state 'review:mustfix->fix'
    }
    Save-QualityLoopState $state
    if ($Json) { $state | ConvertTo-Json -Depth 12 } else { Write-Output "phase=$($state.phase)" }
    exit 0
}

if ($AfterFixClean -or $AfterFixMustFixRemain) {
    $state = Get-QualityLoopState
    if ($AfterFixClean) {
        $state.phase = 'converge'
        $state.review.round = 0
        $state.review.open_must_fix = @()
        Add-History $state 'fix:clean->converge'
    }
    else {
        $nextRound = [int]$state.review.round + 1
        $state.review.round = $nextRound
        if ($nextRound -ge [int]$state.review.max_rounds) {
            $state.phase = 'blocked'
            Add-History $state 'limit:max_review_rounds'
        }
        else {
            $state.phase = 'review'
            Add-History $state "fix:re-review round=$nextRound"
        }
    }
    Save-QualityLoopState $state
    if ($Json) { $state | ConvertTo-Json -Depth 12 } else { Write-Output "phase=$($state.phase) review_round=$($state.review.round)" }
    exit 0
}

if ($ConvergeOutcome) {
    if ($ConvergeOutcome -notin @('tasks_appended', 'converged')) { throw "Invalid -ConvergeOutcome '$ConvergeOutcome'" }
    $state = Get-QualityLoopState
    $state.converge.last_outcome = $ConvergeOutcome
    if ($ConvergeOutcome -eq 'tasks_appended') {
        $state.phase = 'pick'
        $state.cycle = [int]$state.cycle + 1
        $state.limits.cycles_completed = [int]$state.limits.cycles_completed + 1
        Add-History $state 'converge:tasks_appended->pick'
    }
    elseif (Test-AllTasksDone) {
        $state.phase = 'done'
        Add-History $state 'converge:all_done'
    }
    else {
        $state.phase = 'pick'
        Add-History $state 'converge:more_work->pick'
    }
    if ($state.limits.cycles_completed -ge $state.limits.max_cycles) {
        $state.phase = 'blocked'
        Add-History $state 'limit:max_cycles'
    }
    Save-QualityLoopState $state
    Invoke-RegenSequenceBoard
    if ($Json) { $state | ConvertTo-Json -Depth 12 } else { Write-Output "phase=$($state.phase) outcome=$ConvergeOutcome" }
    exit 0
}

if ($Status) {
    Sync-ImplementToReviewIfReady | Out-Null
    $state = Get-QualityLoopState
    $tasksPath = Get-TasksFilePath
    $suggested = Get-UncheckedTaskIds $tasksPath | Select-Object -First 8
    $out = [PSCustomObject]@{
        state                 = $state
        suggested_next_task_ids = $suggested
        open_task_count       = $suggested.Count
        all_tasks_done        = (Test-AllTasksDone)
        state_path            = $statePath
        agent_command         = if ($state.phase -in @('implement', 'review', 'fix', 'converge')) {
            Get-AgentCommandForPhase $state.phase
        } else { $null }
    }
    if ($Json) { $out | ConvertTo-Json -Depth 12 } else {
        Write-Output "phase=$($state.phase) cycle=$($state.cycle) review=$($state.review.round)/$($state.review.max_rounds)"
        Write-Output "picked: $($state.picked.task_ids -join ',')"
        Write-Output "open tasks: $($suggested.Count) (showing: $($suggested -join ', '))"
        if ($out.agent_command) { Write-Output "next agent: $($out.agent_command)" }
    }
    exit 0
}

if ($Orchestrate) {
    $steps = 0
    $maxSteps = if ($UntilDone) { 500 } else { 1 }
    $last = $null
    while ($steps -lt $maxSteps) {
        $last = Invoke-RunStep
        $steps++
        if ($last.status -in @('done', 'blocked')) { break }
        if ($last.status -eq 'agent_required') { break }
    }
    if ($Json) {
        $last | ConvertTo-Json -Depth 12
    }
    else {
        Write-Output $last.handoff
        if ($last.message) { Write-Output $last.message }
    }
    if ($last.status -eq 'done') { exit 0 }
    if ($last.status -eq 'blocked') { exit 2 }
    exit 0
}

Write-Output "Use -Init, -Status, -Run, -PickNext, -ReviewVerdict, -AfterFixClean, -ConvergeOutcome, or -Help"
exit 1