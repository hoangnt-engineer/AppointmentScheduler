#!/usr/bin/env pwsh
# Generate .specify/quality-loop/SEQ-{seq}-LAUNCH.md (five Agent chat prompts) from sequence board.
param(
    [Parameter(Mandatory)]
    [string]$Seq,
    [switch]$Pick,
    [switch]$Init,
    [switch]$Json,
    [switch]$NoAgentsJson,
    [string]$OutPath
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot/common.ps1"

$seqNorm = $Seq.Trim()
if ($seqNorm -match '^\d+$') { $seqNorm = $seqNorm.PadLeft(3, '0') }
if ($seqNorm -notmatch '^\d{3}$') { throw "Invalid -Seq '$Seq' (use 3-digit id, e.g. 008)" }

$repoRoot = Get-RepoRoot
$featureDir = (Get-FeaturePathsEnv).FEATURE_DIR
$boardPath = Join-Path $featureDir '_sequence-board-data.json'
if (-not (Test-Path $boardPath)) {
    throw "Missing $boardPath. Run $featureDir/_gen_sequence_board.ps1"
}

$loopScript = Join-Path $PSScriptRoot 'quality-loop.ps1'
if ($Init) {
    & $loopScript -Init | Out-Null
}

$data = Get-Content $boardPath -Raw | ConvertFrom-Json
$row = $data.rows | Where-Object { $_.seq -eq $seqNorm } | Select-Object -First 1
if (-not $row) { throw "Unknown seq=$seqNorm in _sequence-board-data.json" }

$taskIds = @($row.openTaskIds | Where-Object { $_ })
if ($taskIds.Count -eq 0) { $taskIds = @($row.taskIds | Where-Object { $_ }) }
$tasksCsv = $taskIds -join ','
$verify = $row.verify
if (-not $verify) { $verify = './gradlew compileJava' }
$gradleArgsForVerify = ($verify -replace '^\.\\gradlew\.bat?\s+', '' -replace '^\.\\gradlew\s+', '').Trim()
# verify.ps1 splits on spaces; single-quoted Gradle filters break on Windows (e.g. '*Flyway*').
$gradleArgsForVerify = $gradleArgsForVerify -replace "'", ''
if ($gradleArgsForVerify -match '\*Flyway\*') {
    $gradleArgsForVerify = 'test --tests com.appointmentscheduler.scheduling.FlywayMigrationIT'
}
if (-not $gradleArgsForVerify) { $gradleArgsForVerify = 'compileJava' }

$nextSeq = $null
$nextHint = 'next seq row'
if ($data.next -and $data.next.seq -eq $seqNorm) {
    $ord = [int]$row.order
    $nxt = $data.rows | Where-Object { [int]$_.order -gt $ord } | Sort-Object { [int]$_.order } | Select-Object -First 1
    if ($nxt) {
        $nextSeq = $nxt.seq
        $nextHint = "seq $($nxt.seq) ($($nxt.session))"
    }
}
else {
    $ord = [int]$row.order
    $nxt = $data.rows | Where-Object { [int]$_.order -gt $ord } | Sort-Object { [int]$_.order } | Select-Object -First 1
    if ($nxt) {
        $nextSeq = $nxt.seq
        $nextHint = "seq $($nxt.seq) ($($nxt.session))"
    }
}

$activeRole = 'B'
$phaseHint = 'implement'
$statePath = Join-Path $repoRoot '.specify/quality-loop/state.json'
if (Test-Path $statePath) {
    $state = Get-Content $statePath -Raw | ConvertFrom-Json
    $phaseHint = $state.phase
    $pickedSrc = "$($state.picked.source)"
    $onThisSeq = $pickedSrc -eq "seq:$seqNorm"
    switch ($state.phase) {
        'implement' { $activeRole = if ($onThisSeq) { 'B' } else { 'A' } }
        'pick' { $activeRole = 'B' }
        'review' { $activeRole = if ($onThisSeq) { 'C' } else { 'A' } }
        'fix' { $activeRole = if ($onThisSeq) { 'D' } else { 'A' } }
        'converge' { $activeRole = if ($onThisSeq) { 'E' } else { 'A' } }
        default { $activeRole = 'A' }
    }
}

$builderExtra = ''
if ($row.track -eq 'TEST') {
    $builderExtra = @"

Implement unit/integration tests per tasks.md. No Spring in pure domain tests.
"@
}
elseif ($row.track -eq 'GATE') {
    $builderExtra = 'Complete checklist gates per tasks.md; no feature code unless required.'
}
else {
    $builderExtra = 'Read speckit-implement skill; tasks.md + data-model.md for picked IMPL ids.'
}

function RoleHeader([string]$label, [string]$roleId) {
    if ($roleId -eq $activeRole) { return "## $label (RUN NOW)" }
    return "## $label"
}

$launchDir = Join-Path $repoRoot '.specify/quality-loop'
if (-not $OutPath) {
    $OutPath = Join-Path $launchDir "SEQ-$seqNorm-LAUNCH.md"
}
$agentsPath = Join-Path $launchDir "SEQ-$seqNorm-agents.json"

$repoEsc = $repoRoot
$promptA = @"
You are Quality Loop Agent A (Coordinator) for $repoEsc, seq $seqNorm.

1. Run: powershell -NoProfile -ExecutionPolicy Bypass -File $repoEsc\.specify\scripts\powershell\quality-loop.ps1 -Status -Json
2. Summarize phase, picked tasks ($tasksCsv), agent_command, HANDOFF table for B-E.
3. Do NOT edit source code. Do NOT implement.
4. When B finishes, tell parent to resume Agent C when phase=review.
"@

$promptB = @"
You are Quality Loop Agent B (Builder) for $repoEsc, seq $seqNorm ($($row.track)).

Follow $repoEsc\.cursor\commands\speckit-loop-implement.md. Implement ONLY: $tasksCsv.

1. quality-loop.ps1 -Status -Json — stop unless phase is implement or pick.
2. $builderExtra
3. Verify: $repoEsc\.specify\quality-loop\verify.ps1 -GradleArgs "$gradleArgsForVerify" -TimeoutMinutes 12
4. Mark tasks [x] in tasks.md; regen _gen_sequence_board.ps1 if present.
5. quality-loop.ps1 -Sync
6. Return verify pass/fail and HANDOFF /speckit-loop-review
"@

$promptC = @"
You are Quality Loop Agent C (Reviewer) for $repoEsc, seq $seqNorm.

1. quality-loop.ps1 -Status -Json
2. If phase is NOT review: return STATUS=WAITING only (no last-review).
3. If phase IS review: speckit-loop-review for $tasksCsv; write last-review.md; -ReviewVerdict Ship|MustFix.
4. Tell parent agent_id if Ship so E can be resumed at converge.
"@

$promptD = @"
You are Quality Loop Agent D (Fixer) for $repoEsc, seq $seqNorm.

1. quality-loop.ps1 -Status -Json
2. If phase is NOT fix: return STATUS=WAITING only.
3. If phase IS fix: speckit-loop-fix + speckit-review-remediation; -AfterFixClean or -AfterFixMustFixRemain.
"@

$promptE = @"
You are Quality Loop Agent E (Auditor) for $repoEsc, seq $seqNorm.

1. quality-loop.ps1 -Status -Json
2. If phase is NOT converge: return STATUS=WAITING only.
3. If phase IS converge: speckit-converge (append-only), -ConvergeOutcome converged, -PickNext.
4. Report next seq ($nextHint) and HANDOFF /speckit-loop-start-all seq <next>.
"@

$agentsPayload = [PSCustomObject]@{
    version    = 1
    seq        = $seqNorm
    session    = $row.session
    track      = $row.track
    task_ids   = $taskIds
    repo_root  = $repoRoot
    verify     = $verify
    verify_args = $gradleArgsForVerify
    active_role = $activeRole
    spawn      = [PSCustomObject]@{
        model              = 'composer-2.5'
        subagent_type      = 'generalPurpose'
        run_in_background  = $true
    }
    orchestrator = [PSCustomObject]@{
        resume_chain = @(
            [PSCustomObject]@{ after = 'B'; resume_role = 'C'; when_phase = 'review'; message = 'Builder finished. phase is review. Run review and Ship.' }
            [PSCustomObject]@{ after = 'C'; resume_role = 'E'; when_phase = 'converge'; message = 'Review Shipped. phase is converge. Run converge and PickNext.' }
        )
    }
    agents     = @(
        [PSCustomObject]@{ role = 'A'; description = "Loop A Coordinator seq$seqNorm"; prompt = $promptA.Trim() }
        [PSCustomObject]@{ role = 'B'; description = "Loop B Builder seq$seqNorm"; prompt = $promptB.Trim() }
        [PSCustomObject]@{ role = 'C'; description = "Loop C Reviewer seq$seqNorm"; prompt = $promptC.Trim() }
        [PSCustomObject]@{ role = 'D'; description = "Loop D Fixer seq$seqNorm"; prompt = $promptD.Trim() }
        [PSCustomObject]@{ role = 'E'; description = "Loop E Auditor seq$seqNorm"; prompt = $promptE.Trim() }
    )
}

if (-not $NoAgentsJson) {
    $agentsPayload | ConvertTo-Json -Depth 8 | Set-Content -Encoding utf8 $agentsPath
}

$md = @"
# Seq ${seqNorm} - five Cursor sessions

**Row ${seqNorm}:** $($row.session) | $($row.track) | **$tasksCsv**
**Verify:** ``$verify``
**Slices:** $($row.slices) | **Prereqs:** $($row.prereqs)
**State phase (at generation):** ``$phaseHint`` | **Active role:** **$activeRole**

**Model:** Composer **2.5** (not Fast). Repo: ``$repoRoot``.

**Pre-IT:** ``docker pull postgres:16-alpine`` before Testcontainers suites.

---

$(RoleHeader 'A — Coordinator' 'A')

``````text
/caveman
/ponytail full

Coordinator. seq $seqNorm cycle 1.

quality-loop.cmd status
/speckit-quality-loop status

Orchestrate HANDOFFs only. No src edits.
``````

---

$(RoleHeader 'B — Builder' 'B')

``````text
/caveman
/ponytail full

Builder. seq $seqNorm $($row.track). Tasks: $tasksCsv.

/speckit-loop-implement

$builderExtra
Verify: .\.specify\quality-loop\verify.ps1 -GradleArgs "$gradleArgsForVerify" -TimeoutMinutes 12
Mark [x] in tasks.md; quality-loop.ps1 -Sync; HANDOFF C.
``````

---

$(RoleHeader 'C — Reviewer' 'C')

``````text
/caveman
/ponytail full

Reviewer. seq $seqNorm picked $tasksCsv.

/speckit-loop-review

phase must be review. deep-code-review branch changes.
Save .specify/quality-loop/last-review.md
Ship → converge HANDOFF E; Must fix → HANDOFF D.
``````

---

$(RoleHeader 'D — Fixer' 'D')

``````text
/caveman
/ponytail full

Fixer. seq $seqNorm.

/speckit-loop-fix

WAIT phase=fix. /caveman /ponytail full on HANDOFF.
``````

---

$(RoleHeader 'E — Auditor' 'E')

``````text
/caveman
/ponytail full

Auditor. seq $seqNorm.

/speckit-loop-converge

WAIT phase=converge. Next pick $nextHint (-PickNext).
``````

---

## Quick start (this seq)

1. **Command:** ``/speckit-loop-start-all seq $seqNorm`` — picks work, writes this file + ``SEQ-$seqNorm-agents.json``, **spawns five subagents**.
2. Optional manual: paste blocks **A**–**E** into five chats instead of subagents.
3. Parent orchestrator resumes **C** when ``phase=review``, **E** when ``phase=converge``.

``````text
HANDOFF received — your loop command now. /caveman /ponytail full
``````

**Generated:** $(Get-Date -Format 'yyyy-MM-dd HH:mm zzz')
"@

[System.IO.File]::WriteAllText($OutPath, $md, (New-Object System.Text.UTF8Encoding $false))

$pickedState = $null
if ($Pick) {
    $pickedState = & $loopScript -PickNext -PickSeq $seqNorm -Json | ConvertFrom-Json
}

$out = [PSCustomObject]@{
    seq           = $seqNorm
    session       = $row.session
    track         = $row.track
    task_ids      = $taskIds
    verify        = $verify
    launch_path   = $OutPath
    agents_path   = if (-not $NoAgentsJson) { $agentsPath } else { $null }
    active_role   = $activeRole
    next_seq      = $nextSeq
    picked        = $pickedState
    spawn_agents  = (-not $NoAgentsJson)
}

if ($Json) {
    $out | ConvertTo-Json -Depth 8
}
else {
    Write-Output "Launch file: $OutPath"
    Write-Output "Tasks: $tasksCsv | Track: $($row.track) | Active role: $activeRole"
    if ($Pick -and $pickedState) {
        Write-Output "Picked phase=$($pickedState.phase) tasks=$($pickedState.picked.task_ids -join ',')"
    }
    if (-not $NoAgentsJson) {
        Write-Output "Agents manifest: $agentsPath"
        Write-Output "Parent: spawn 5 Task subagents from agents file (see /speckit-loop-start-all)."
    }
    else {
        Write-Output "Open five Agent chats and paste sections A-E from the launch file."
    }
}