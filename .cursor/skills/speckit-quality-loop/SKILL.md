---
name: speckit-quality-loop
description: >-
  Orchestrate implement → deep-review → fix → converge until spec gaps are zero.
  Supports single-agent ticks or multi-agent handoffs via .specify/quality-loop/state.json.
  Use with /speckit-quality-loop, /speckit-loop-implement, /speckit-loop-review, /speckit-loop-fix,
  /speckit-loop-converge.
disable-model-invocation: true
---

# Spec Kit quality loop

Close the feature with **implemented tasks**, **review-clean code**, and
**converged spec** — looping until all three align.

Design reference: `.specify/quality-loop/README.md`.

## Modes

| Mode | How | When |
|------|-----|------|
| **Orchestrator** | `/speckit-quality-loop` or `tick` | One agent runs phases until `done` or `blocked` |
| **Role** | `/speckit-loop-implement` etc. | Separate agents/automations per phase |

Always initialize once:

```powershell
.\.specify\scripts\powershell\quality-loop.ps1 -Init
```

## State machine

Read `phase` from `.specify/quality-loop/state.json` (or `-Status -Json`).

| phase | Action | Next phase |
|-------|--------|------------|
| `idle` / `pick` | Pick work (below); write `picked.task_ids` | `implement` |
| `implement` | Run `speckit-implement` scoped to picked ids only | `review` |
| `review` | Run `deep-code-review` on **branch changes**; save report to `.specify/quality-loop/last-review.md` | `fix` or `converge` |
| `fix` | Run `speckit-review-remediation`; re-review if Must fix remained | `review` or `converge` |
| `converge` | Run `speckit-converge` | `pick` or `done` |
| `done` | Report success | — |
| `blocked` | Stop; user intervenes | — |

Prefer script transitions (Windows PowerShell 5.1 compatible):

- `-Sync`, `-ReviewVerdict`, `-AfterFixClean`, `-AfterFixMustFixRemain`, `-ConvergeOutcome`
- Manual override: `quality-loop.ps1 -SetPhase <name>`

Increment cycle when leaving `converge` toward `pick`:

```powershell
.\.specify\scripts\powershell\quality-loop.ps1 -IncrementCycle 1
```

## Pick work

1. Run `check-prerequisites.ps1 -Json -RequireTasks -IncludeTasks`.
2. Read `FEATURE_DIR/tasks.md` and `implementation-sequence.md`.
3. Priority:
   - Open tasks in the latest `## Phase …: Convergence` section (CRITICAL first).
   - Else lowest **Seq** with prerequisites `[x]`.
   - Else first `- [ ] T###` matching one Track session (do not mix TEST+IMPL).
4. Store in state `picked`: `task_ids`, `session_label`, `track`, `source`.
5. `$ARGUMENTS` may override: `T012 T013` or `seq 005`.

## Implement phase

- Follow **`speckit-implement`** but **only** complete `picked.task_ids` (and
  their explicit prerequisites if undone).
- Mark `[X]` in `tasks.md` for finished tasks.
- Run the Verify command from the sequence row.
- Set `phase=review`.

**HANDOFF** (multi-agent):

```text
HANDOFF: phase=review | run /speckit-loop-review | state=.specify/quality-loop/state.json
```

## Review phase

- Follow **`deep-code-review`** (branch changes).
- Persist full report to `.specify/quality-loop/last-review.md`.
- Parse Must fix / Should fix into `review.open_must_fix`.
- Verdict **Ship** (no Must fix) → `phase=converge`.
- Else → `phase=fix` (reset `review.round` to 0 if new implement batch).

**HANDOFF**:

```text
HANDOFF: phase=fix | run /speckit-loop-fix | state=.specify/quality-loop/state.json
```

## Fix phase

- Follow **`speckit-review-remediation`**.
- If Must fix remain and `review.round < max_rounds` → `phase=review`.
- If clean → `phase=converge`.

## Converge phase

- Follow **`speckit-converge`** (append-only tasks).
- `tasks_appended` → store `converge.last_outcome=tasks_appended`; `phase=pick`.
- `converged` and **no** unchecked non-gate tasks → `phase=done`.
- `converged` but normal tasks remain → `phase=pick`.

**HANDOFF**:

```text
HANDOFF: phase=pick | run /speckit-loop-implement | state=.specify/quality-loop/state.json
```

## Review → fix → review (max 3 rounds)

After each **review** that is not Ship:

```powershell
.\.specify\scripts\powershell\quality-loop.ps1 -ReviewVerdict MustFix -MustFixItems @('finding1','finding2')
```

After **fix** when code is clean (re-test green):

```powershell
.\.specify\scripts\powershell\quality-loop.ps1 -AfterFixClean
```

If Must fix still remain:

```powershell
.\.specify\scripts\powershell\quality-loop.ps1 -AfterFixMustFixRemain
```

When `review.round >= review.max_rounds` (default **3**), state becomes **`blocked`**
(`limit:max_review_rounds`). User must clear findings or reset round via `-SetPhase pick`.

After **converge**:

```powershell
.\.specify\scripts\powershell\quality-loop.ps1 -ConvergeOutcome converged
# or
.\.specify\scripts\powershell\quality-loop.ps1 -ConvergeOutcome tasks_appended
```

## `run until done` (automatic orchestrator)

When `$ARGUMENTS` contains **`run`**, **`run until done`**, **`tick all`**, or **`auto`**:

1. `quality-loop.ps1 -Init` if missing state.
2. Set `review.max_rounds = 3` unless user overrides.
3. **Loop in this same chat** until `status=done` or `status=blocked`:

   ```text
   repeat:
     -Run -Json                    # picks next seq automatically when phase=pick
     if status=done → report success; stop
     if status=blocked → report limits; stop
     if status=agent_required → execute agent_command for current phase ONLY:
       implement → speckit-implement (picked tasks)
       review    → deep-code-review; save last-review.md; -ReviewVerdict Ship|MustFix
       fix       → speckit-review-remediation; -AfterFixClean|-AfterFixMustFixRemain
       converge  → speckit-converge; -ConvergeOutcome ...
     After implement: mark [x] in tasks.md; -Sync or rely on auto implement→review
     Regen: specs/.../_gen_sequence_board.ps1 after tasks.md edits
   ```

4. **Ship** after review → `converge` (not another review round).
5. **All tasks `[x]`** → `-ConvergeOutcome converged` sets `phase=done`.

CLI helpers (repo root):

```powershell
.\quality-loop.cmd init
.\quality-loop.cmd run        # one mechanical + agent step as JSON
.\.specify\scripts\powershell\quality-loop-runner.ps1
```

## Orchestrator `tick` (single step)

For `/speckit-quality-loop tick` (one agent phase per message):

1. `-Status -Json` — if `blocked` or `done`, report and stop.
2. `quality-loop.ps1 -Run -Json` — run returned `agent_command`.
3. Apply phase transitions with script switches above before next `-Run`.

## Single-agent vs multi-agent

- **Single**: run `tick` until `done`.
- **Multi**: each role command **only** runs when `phase` matches; otherwise
  print wait message with current phase and poll hint:

  ```powershell
  while ($true) {
    $s = .\.specify\scripts\powershell\quality-loop.ps1 -Status -Json | ConvertFrom-Json
    if ($s.state.phase -eq 'review') { break }
    Start-Sleep -Seconds 30
  }
  ```

## Stop conditions

- `converge` reports converged **and** all `tasks.md` items `[X]` (except
  intentional deferred gates documented in tasks header).
- `max_cycles` exceeded → `blocked`.
- User `/speckit-quality-loop stop` → `phase=idle`, do not delete state file.