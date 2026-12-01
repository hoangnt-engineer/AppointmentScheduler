# Implement → Review → Fix → Converge loop

Multi-agent (or single-agent) pipeline that ships feature work with quality gates
before checking spec convergence.

**Hybrid OpenCode (Builder) + Cursor (A,C,D,E)?** → **[SESSION-PROMPTS.md](./SESSION-PROMPTS.md)**.  
**One seq, five chats (generated)?** → **`/speckit-loop-start-all seq 008`** → **[SEQ-008-LAUNCH.md](./SEQ-008-LAUNCH.md)**.

**All Cursor roles?** → **[AGENTS-START.md](./AGENTS-START.md)**.

### Start five roles for any seq

```text
/speckit-loop-start-all seq 008
```

Spawns **five Task subagents** from `SEQ-008-agents.json` (or `noagents` for markdown only).  
CLI: `.\quality-loop.cmd launch 008` — `nopick` skips state pick; generator always writes `-agents.json` unless scripted with `-NoAgentsJson`.

## Flow

```mermaid
stateDiagram-v2
    [*] --> pick
    pick --> implement: open work found
    pick --> converge: no impl tasks open
    implement --> review: tasks marked complete
    review --> fix: Must fix findings
    review --> converge: Ship or only Nice to have
    fix --> review: re-review same scope
    converge --> pick: tasks_appended
    converge --> done: converged and no open tasks
    converge --> implement: converged but tasks remain
    done --> [*]
```

| Phase | Agent role | Command | Skill |
|-------|------------|---------|-------|
| Pick | Planner | (inside loop) | `speckit-quality-loop` |
| Implement | Builder | `/speckit-loop-implement` | `speckit-implement` |
| Review | Reviewer | `/speckit-loop-review` | `deep-code-review` |
| Fix | Fixer | `/speckit-loop-fix` | `speckit-review-remediation` |
| Converge | Auditor | `/speckit-loop-converge` | `speckit-converge` |

**Orchestrator** (one chat runs the full cycle): `/speckit-quality-loop` or
`/speckit-quality-loop tick`.

## Task picking

1. Unchecked tasks under the latest `## Phase N: Convergence` (CRITICAL/HIGH first).
2. Else the lowest **Seq** row in `implementation-sequence.md` whose prerequisites are `[x]`.
3. Else the first unchecked task in `tasks.md` (respect **Track** rules in `implementation-sessions.md`).

Pass explicit task ids: `/speckit-quality-loop start T012 T013`.

## Shared state

File: `.specify/quality-loop/state.json` (gitignored; example in `state.example.json`).

```powershell
.\.specify\scripts\powershell\quality-loop.ps1 -Init
.\.specify\scripts\powershell\quality-loop.ps1 -Status -Json
.\.specify\scripts\powershell\quality-loop.ps1 -SetPhase review
```

Review agents **wait** by polling until `phase` is `review` (Automation cron or human handoff).

## Multi-agent handoff

Each role command ends with:

```text
HANDOFF: phase=<next> | run /<next-command> | state=.specify/quality-loop/state.json
```

Chain in separate Cursor Agent chats or Automations:

1. Automation A: on push / schedule → `/speckit-loop-implement`
2. Automation B: polls `phase=review` → `/speckit-loop-review`
3. Automation C: polls `phase=fix` → `/speckit-loop-fix`
4. Automation D: polls `phase=converge` → `/speckit-loop-converge`
5. Repeat until `phase=done`

## Extension hooks

Copy `.specify/extensions.yml.example` to `.specify/extensions.yml` to wire
Spec Kit hooks (`after_implement` → review queue, `after_converge` → next pick).

## What blocks implement

| Area | Blocker | Unblock |
|------|---------|---------|
| Loop phase | `phase` not `implement`/`pick` | Finish review/fix/converge; `quality-loop.ps1 -Sync` |
| Loop limits | `phase=blocked` (3 review rounds / 50 cycles) | Fix findings or `-SetPhase pick` after user OK |
| Picker | No `next` in `_sequence-board-data.json` | Regen board; fix `tasks.md` prereqs |
| Sequence | Row `status: blocked` | Complete `blockedBy` seq (e.g. **008** needs **007**) |
| Tracks | TEST+IMPL in one pick | One track per session |
| Spec Kit | `speckit-implement` checklists unchecked | User confirms proceed or complete checklists |
| Gates | **T086** before **T023**; **T115** before **T056** | Complete GATE tasks when those rows are due |
| Verify | Gradle fail / hang; missing `postgres:16-alpine` | `gradle --stop`; `docker pull postgres:16-alpine` |
| Env | Missing `state.json` | `quality-loop.cmd init` |

Pre-IT: `docker pull postgres:16-alpine` once per machine.

## Verify commands (agents)

Every Gradle or shell verify in the loop:

1. **Timeout:** set `block_until_ms` above expected runtime (compile ~2m; one Testcontainers IT ~5–10m). If the run hits the cap, read the terminal log — do not assume pass.
2. **Read log:** on failure, timeout, or exit `4294967295` (killed), inspect stdout and `build/reports/tests/test/`, `build/test-results/test/`.
3. **Fix and rerun:** `build/test-results` lock → `gradlew --stop`, no other Gradle on same repo, retry `--no-daemon`.
4. **Handoff:** state whether verify passed, failed, or was skipped.

**Windows:** pass `verify.ps1 -GradleArgs` **without** single quotes inside the filter (use `test --tests *FlywayMigration*` or a fully qualified class name). Nested quotes make Gradle treat `'*Flyway*'` as a literal test name.

## Safety limits

| Limit | Default | When hit |
|-------|---------|----------|
| `max_cycles` | 50 | Stop; report `blocked` |
| `max_review_rounds` | 3 per implement batch | `phase=blocked` (`limit:max_review_rounds`) |
| Same finding twice | — | Stop fix loop; user decides |

## Run until all tasks done

**One Cursor chat:** `/speckit-quality-loop run until done` (see skill).

**CLI (next step as JSON):**

```powershell
.\quality-loop.cmd init
.\quality-loop.cmd run          # one step (JSON)
.\quality-loop.cmd auto         # next step; exit 3 when agent work required
.\.specify\scripts\powershell\quality-loop.ps1 -Sync          # implement->review when picked [x]
.\.specify\scripts\powershell\quality-loop.ps1 -ReviewVerdict Ship
.\.specify\scripts\powershell\quality-loop.ps1 -AfterFixClean
.\.specify\scripts\powershell\quality-loop.ps1 -ConvergeOutcome converged
```

Script picks the next **SEQ** from `_sequence-board-data.json` when `phase=pick`.

## Related

- `/deep-review` — ad-hoc review without the loop
- `/speckit-converge` — spec gap check only
- `.specify/workflows/implement-review-converge.yml` — workflow manifest for tooling