# Seq 008 - five Cursor sessions

**Row 008:** P2-TEST-UNIT-A | TEST | **T023,T024,T112**
**Verify:** `.\gradlew test --tests '*Overlap*','*Policy*','*Eligibility*'`
**Slices:** S10-S11 | **Prereqs:** 007
**Status:** **CLOSED** (Ship 2026-12-01) | Next: **seq 009**

**Model:** Composer **2.5** (not Fast). Repo: `D:\AppointmentScheduler`.

**Pre-IT:** `docker pull postgres:16-alpine` before Testcontainers suites.

---

## A â€” Coordinator

```text
/caveman
/ponytail full

Coordinator. seq 008 cycle 1.

quality-loop.cmd status
/speckit-quality-loop status

Orchestrate HANDOFFs only. No src edits.
```

---

## B â€” Builder (RUN NOW)

```text
/caveman
/ponytail full

Builder. seq 008 TEST. Tasks: T023,T024,T112.

/speckit-loop-implement


Implement unit/integration tests per tasks.md. No Spring in pure domain tests.
Verify: .\.specify\quality-loop\verify.ps1 -GradleArgs "test --tests '*Overlap*','*Policy*','*Eligibility*'" -TimeoutMinutes 12
Mark [x] in tasks.md; quality-loop.ps1 -Sync; HANDOFF C.
```

---

## C â€” Reviewer

```text
/caveman
/ponytail full

Reviewer. seq 008 picked T023,T024,T112.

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

Fixer. seq 008.

/speckit-loop-fix

WAIT phase=fix. /caveman /ponytail full on HANDOFF.
```

---

## E â€” Auditor

```text
/caveman
/ponytail full

Auditor. seq 008.

/speckit-loop-converge

WAIT phase=converge. Next pick seq 009 (P2-TEST-IT) (-PickNext).
```

---

## Quick start (this seq)

1. **Command:** `/speckit-loop-start-all seq 008` (regenerates this file).
2. Open **five** Agent chats; paste blocks **A**â€“**E** above.
3. Start **B** first; others poll `quality-loop.cmd status`.

```text
HANDOFF received â€” your loop command now. /caveman /ponytail full
```

**Generated:** 2026-12-01 12:54 +07:00