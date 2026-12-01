# Seq 010 - five Cursor sessions

**Row 010:** P3-US1-TEST-A | TEST | **T026,T027,T113,T116**
**Verify:** `.\gradlew testClasses`
**Slices:** S20-S21 | **Prereqs:** 008,009
**State phase (at generation):** `implement` | **Active role:** **B**

**Model:** Composer **2.5** (not Fast). Repo: `D:\AppointmentScheduler`.

**Pre-IT:** `docker pull postgres:16-alpine` before Testcontainers suites.

---

## A â€” Coordinator

```text
/caveman
/ponytail full

Coordinator. seq 010 cycle 1.

quality-loop.cmd status
/speckit-quality-loop status

Orchestrate HANDOFFs only. No src edits.
```

---

## B â€” Builder (RUN NOW)

```text
/caveman
/ponytail full

Builder. seq 010 TEST. Tasks: T026,T027,T113,T116.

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

Reviewer. seq 010 picked T026,T027,T113,T116.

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

Fixer. seq 010.

/speckit-loop-fix

WAIT phase=fix. /caveman /ponytail full on HANDOFF.
```

---

## E â€” Auditor

```text
/caveman
/ponytail full

Auditor. seq 010.

/speckit-loop-converge

WAIT phase=converge. Next pick seq 011 (P3-US1-TEST-B) (-PickNext).
```

---

## Quick start (this seq)

1. **Command:** `/speckit-loop-start-all seq 010` â€” picks work, writes this file + `SEQ-010-agents.json`, **spawns five subagents**.
2. Optional manual: paste blocks **A**â€“**E** into five chats instead of subagents.
3. Parent orchestrator resumes **C** when `phase=review`, **E** when `phase=converge`.

```text
HANDOFF received â€” your loop command now. /caveman /ponytail full
```

**Generated:** 2026-12-01 13:13 +07:00