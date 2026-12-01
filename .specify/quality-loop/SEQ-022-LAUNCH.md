# Seq 022 - five Cursor sessions

**Row 022:** P5-TEST-SC005 | TEST | **T076**
**Verify:** `.\gradlew test --tests '*ProblemDetails*'`
**Slices:** S90 | **Prereqs:** 014,021
**State phase (at generation):** `implement` | **Active role:** **B**

**Model:** Composer **2.5** (not Fast). Repo: `D:\AppointmentScheduler`.

**Pre-IT:** `docker pull postgres:16-alpine` before Testcontainers suites.

---

## A â€” Coordinator

```text
/caveman
/ponytail full

Coordinator. seq 022 cycle 1.

quality-loop.cmd status
/speckit-quality-loop status

Orchestrate HANDOFFs only. No src edits.
```

---

## B â€” Builder (RUN NOW)

```text
/caveman
/ponytail full

Builder. seq 022 TEST. Tasks: T076.

/speckit-loop-implement


Implement unit/integration tests per tasks.md. No Spring in pure domain tests.
Verify: .\.specify\quality-loop\verify.ps1 -GradleArgs "test --tests *ProblemDetails*" -TimeoutMinutes 12
Mark [x] in tasks.md; quality-loop.ps1 -Sync; HANDOFF C.
```

---

## C â€” Reviewer

```text
/caveman
/ponytail full

Reviewer. seq 022 picked T076.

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

Fixer. seq 022.

/speckit-loop-fix

WAIT phase=fix. /caveman /ponytail full on HANDOFF.
```

---

## E â€” Auditor

```text
/caveman
/ponytail full

Auditor. seq 022.

/speckit-loop-converge

WAIT phase=converge. Next pick seq 023 (P0-GATE-B) (-PickNext).
```

---

## Quick start (this seq)

1. **Command:** `/speckit-loop-start-all seq 022` â€” picks work, writes this file + `SEQ-022-agents.json`, **spawns five subagents**.
2. Optional manual: paste blocks **A**â€“**E** into five chats instead of subagents.
3. Parent orchestrator resumes **C** when `phase=review`, **E** when `phase=converge`.

```text
HANDOFF received â€” your loop command now. /caveman /ponytail full
```

**Generated:** 2026-12-01 15:14 +07:00