# Seq 016 - five Cursor sessions

**Row 016:** P4-US2-TEST | TEST | **T042,T043,T044,T045,T114**
**Verify:** `.\gradlew testClasses`
**Slices:** S30-S33 | **Prereqs:** 015
**State phase (at generation):** `implement` | **Active role:** **B**

**Model:** Composer **2.5** (not Fast). Repo: `D:\AppointmentScheduler`.

**Pre-IT:** `docker pull postgres:16-alpine` before Testcontainers suites.

---

## A â€” Coordinator

```text
/caveman
/ponytail full

Coordinator. seq 016 cycle 1.

quality-loop.cmd status
/speckit-quality-loop status

Orchestrate HANDOFFs only. No src edits.
```

---

## B â€” Builder (RUN NOW)

```text
/caveman
/ponytail full

Builder. seq 016 TEST. Tasks: T042,T043,T044,T045,T114.

/speckit-loop-implement


Implement unit/integration tests per tasks.md. No Spring in pure domain tests.
Verify: .\.specify\quality-loop\verify.ps1 -GradleArgs "testClasses" -TimeoutMinutes 12
Mark [x] in tasks.md; quality-loop.ps1 -Sync; HANDOFF C.
```

---

## C â€” Reviewer

```text
/caveman
/ponytail full

Reviewer. seq 016 picked T042,T043,T044,T045,T114.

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

Fixer. seq 016.

/speckit-loop-fix

WAIT phase=fix. /caveman /ponytail full on HANDOFF.
```

---

## E â€” Auditor

```text
/caveman
/ponytail full

Auditor. seq 016.

/speckit-loop-converge

WAIT phase=converge. Next pick seq 017 (P4-US2-IMPL) (-PickNext).
```

---

## Quick start (this seq)

1. **Command:** `/speckit-loop-start-all seq 016` â€” picks work, writes this file + `SEQ-016-agents.json`, **spawns five subagents**.
2. Optional manual: paste blocks **A**â€“**E** into five chats instead of subagents.
3. Parent orchestrator resumes **C** when `phase=review`, **E** when `phase=converge`.

```text
HANDOFF received â€” your loop command now. /caveman /ponytail full
```

**Generated:** 2026-12-01 14:47 +07:00