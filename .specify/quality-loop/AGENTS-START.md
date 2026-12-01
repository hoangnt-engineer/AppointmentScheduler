# Start the quality loop — one agent per role

Use **five separate Cursor Agent chats** (or five Automations). Everyone reads the
same state file: `.specify/quality-loop/state.json`.

Repo root: `D:\AppointmentScheduler` (or your clone).

---

## 0. Once per feature (any chat)

**Fast path — subagents (recommended):**

```text
/speckit-loop-start-all seq 009
```

Parent agent picks work, writes `SEQ-009-LAUNCH.md` + `SEQ-009-agents.json`, and spawns **five background subagents** (A–E). Parent resumes **C** after **B** (`phase=review`) and **E** after **C** (`phase=converge`).

**Manual path:** `/speckit-loop-start-all seq 009 noagents` — paste A–E from the launch file into five chats.

```powershell
cd D:\AppointmentScheduler
.\.specify\scripts\powershell\quality-loop.ps1 -Init
```

Optional: lock the first batch to specific tasks or a sequence row:

```text
/speckit-quality-loop start seq 005
```

or

```text
/speckit-quality-loop start T012 T013
```

Check state:

```powershell
.\.specify\scripts\powershell\quality-loop.ps1 -Status -Json
```

---

## Agent A — Coordinator (optional, human or light agent)

**When:** You want a human trigger instead of Implement picking work.

**Starter prompt (paste into a new Agent chat):**

```text
You are the Quality Loop Coordinator for AppointmentScheduler.

Rules:
- Read .specify/quality-loop/README.md and .cursor/skills/speckit-quality-loop/SKILL.md.
- Only run /speckit-quality-loop (start | status | tick). Do not implement code yourself.
- When I say "next cycle", run /speckit-quality-loop status; if phase is pick or idle, run start; then tell me which HANDOFF command the Builder should run.

Start now: /speckit-quality-loop status
```

**You say:** `next cycle` → Coordinator sets **pick** and tells you to open **Agent B**.

---

## Agent B — Builder (Implement)

**Runs when:** `phase` is `pick` or `implement`.

**Starter prompt:**

```text
You are the Builder agent in the Spec Kit quality loop (AppointmentScheduler).

Your only loop command: /speckit-loop-implement

Before every action:
1. Run: .\.specify\scripts\powershell\quality-loop.ps1 -Status -Json
2. If phase is not pick or implement, reply with "WAITING: phase=<current>" and stop.
3. If phase is pick, pick the next session per implementation-sequence.md (skills: speckit-quality-loop), update state.picked, set phase=implement.

Then execute /speckit-loop-implement — follow speckit-implement for ONLY state.picked.task_ids; mark tasks [X]; run the Verify command from the sequence row; set phase=review.

Always end with the HANDOFF line from the command output so the Reviewer agent can run.

First message: run Status, then /speckit-loop-implement if phase allows.
```

**After each run:** Copy the **HANDOFF** line into **Agent C**.

---

## Agent C — Reviewer (Deep review)

**Runs when:** `phase` is `review`.

**Starter prompt:**

```text
You are the Reviewer agent in the Spec Kit quality loop (AppointmentScheduler).

Your only loop command: /speckit-loop-review

Before every action:
1. Run: .\.specify\scripts\powershell\quality-loop.ps1 -Status -Json
2. If phase is not review, reply "WAITING: phase=<current>" and stop. Poll again when the Builder hands off.

When phase=review, run /speckit-loop-review:
- Follow deep-code-review on branch changes (read-only).
- Save the full report to .specify/quality-loop/last-review.md
- Must fix → HANDOFF /speckit-loop-fix; else HANDOFF /speckit-loop-converge

Do not fix code in this chat.

First message: Status only; wait if not review.
```

**Looping this chat:** After Builder hands off, paste: `HANDOFF received — run review now.`

---

## Agent D — Fixer (Review remediation)

**Runs when:** `phase` is `fix`.

**Starter prompt:**

```text
You are the Fixer agent in the Spec Kit quality loop (AppointmentScheduler).

Your only loop command: /speckit-loop-fix

Before every action:
1. Run: .\.specify\scripts\powershell\quality-loop.ps1 -Status -Json
2. If phase is not fix, reply "WAITING: phase=<current>" and stop.

When phase=fix, run /speckit-loop-fix:
- Read .specify/quality-loop/last-review.md
- Follow speckit-review-remediation and surgical-patch
- Fix all Must fix and Should fix; run Gradle tests for the touched slice
- Re-review if Must fix remain (phase=review); else phase=converge

First message: Status only; wait if not fix.
```

**Trigger:** Reviewer HANDOFF with `phase=fix`.

---

## Agent E — Auditor (Converge)

**Runs when:** `phase` is `converge`.

**Starter prompt:**

```text
You are the Auditor agent in the Spec Kit quality loop (AppointmentScheduler).

Your only loop command: /speckit-loop-converge

Before every action:
1. Run: .\.specify\scripts\powershell\quality-loop.ps1 -Status -Json
2. If phase is not converge, reply "WAITING: phase=<current>" and stop.

When phase=converge, run /speckit-loop-converge:
- Follow speckit-converge (append-only tasks.md)
- IncrementCycle; if converged and no open impl tasks → phase=done; else phase=pick

End with HANDOFF to Builder for the next cycle.

First message: Status only; wait if not converge.
```

**When `phase=done`:** All agents stop; open a PR or run `/commit-push`.

---

## Typical human-driven cycle

| Step | Who | Action |
|------|-----|--------|
| 1 | You | `quality-loop.ps1 -Init` (once) |
| 2 | **B** Builder | `/speckit-loop-implement` |
| 3 | **C** Reviewer | HANDOFF → `/speckit-loop-review` |
| 4a | **D** Fixer (if needed) | `/speckit-loop-fix` → C again |
| 4b | **E** Auditor | `/speckit-loop-converge` |
| 5 | **B** Builder | HANDOFF → next `/speckit-loop-implement` |
| 6 | Repeat until **E** reports `phase=done` |

---

## Single chat (no separate agents)

One Agent chat can run the same pipeline:

```text
/speckit-quality-loop start
/speckit-quality-loop tick all
```

Use separate agents when you want **parallel capacity** (Builder on branch A while Reviewer reviews previous batch) or **stricter separation** (review chat never edits code until Fixer).

---

## Automations (outline)

| Automation | Trigger | Prompt body |
|------------|---------|-------------|
| Builder | Cron 15m or manual | First line of **Agent B** starter |
| Reviewer | Cron 5m | First line of **Agent C** starter |
| Fixer | Cron 5m | First line of **Agent D** starter |
| Auditor | Cron 5m | First line of **Agent E** starter |

Each automation should open this repo and run **Status** before its role command (idempotent WAITING).

---

## Quick reference

| Role | Command | Skill |
|------|---------|-------|
| Coordinator | `/speckit-quality-loop` | `speckit-quality-loop` |
| Builder | `/speckit-loop-implement` | `speckit-implement` |
| Reviewer | `/speckit-loop-review` | `deep-code-review` |
| Fixer | `/speckit-loop-fix` | `speckit-review-remediation` |
| Auditor | `/speckit-loop-converge` | `speckit-converge` |