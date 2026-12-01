# Seq 021 - five Cursor sessions

**Row 021:** P5-IMPL-OPS | IMPL | **T053,T055**
**Verify:** `Actuator public only`
**Slices:** S42 | **Prereqs:** 018
**State phase (at generation):** `implement` | **Active role:** **B**

**Model:** Composer **2.5** (not Fast). Repo: `D:\AppointmentScheduler`.

**Pre-IT:** `docker pull postgres:16-alpine` before Testcontainers suites.

---

## A â€” Coordinator

```text
/caveman
/ponytail full

Coordinator. seq 021 cycle 1.

quality-loop.cmd status
/speckit-quality-loop status

Orchestrate HANDOFFs only. No src edits.
```

---

## B â€” Builder (RUN NOW)

```text
/caveman
/ponytail full

Builder. seq 021 IMPL. Tasks: T053,T055.

/speckit-loop-implement

Read speckit-implement skill; tasks.md + data-model.md for picked IMPL ids.
Verify: .\.specify\quality-loop\verify.ps1 -GradleArgs "Actuator public only" -TimeoutMinutes 12
Mark [x] in tasks.md; quality-loop.ps1 -Sync; HANDOFF C.
```

---

## C â€” Reviewer

```text
/caveman
/ponytail full

Reviewer. seq 021 picked T053,T055.

/speckit-loop-review

phase must be review. deep-code-review branch changes.
Save .specify/quality-loop/last-review.md
Ship â†’ converge HANDOFF E; Must fix â†’ HANDOFF D.
```

---

## D â€” Fixer

```text
/caveman
/ponytail full

Fixer. seq 021.

/speckit-loop-fix

WAIT phase=fix. /caveman /ponytail full on HANDOFF.
```

---

## E â€” Auditor

```text
/caveman
/ponytail full

Auditor. seq 021.

/speckit-loop-converge

WAIT phase=converge. Next pick seq 022 (P5-TEST-SC005) (-PickNext).
```

---

## Quick start (this seq)

1. **Command:** `/speckit-loop-start-all seq 021` â€” picks work, writes this file + `SEQ-021-agents.json`, **spawns five subagents**.
2. Optional manual: paste blocks **A**â€“**E** into five chats instead of subagents.
3. Parent orchestrator resumes **C** when `phase=review`, **E** when `phase=converge`.

```text
HANDOFF received â€” your loop command now. /caveman /ponytail full
```

**Generated:** 2026-12-01 15:10 +07:00