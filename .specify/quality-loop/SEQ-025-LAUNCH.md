# Seq 025 - five Cursor sessions

**Row 025:** P6-POLISH | MIXED | **T058,T059,T060,T061**
**Verify:** `T060 quickstart 1-10`
**Slices:** S95 | **Prereqs:** 024
**State phase (at generation):** `implement` | **Active role:** **B**

**Model:** Composer **2.5** (not Fast). Repo: `D:\AppointmentScheduler`.

**Pre-IT:** `docker pull postgres:16-alpine` before Testcontainers suites.

---

## A â€” Coordinator

```text
/caveman
/ponytail full

Coordinator. seq 025 cycle 1.

quality-loop.cmd status
/speckit-quality-loop status

Orchestrate HANDOFFs only. No src edits.
```

---

## B â€” Builder (RUN NOW)

```text
/caveman
/ponytail full

Builder. seq 025 MIXED. Tasks: T058,T059,T060,T061.

/speckit-loop-implement

Read speckit-implement skill; tasks.md + data-model.md for picked IMPL ids.
Verify: .\.specify\quality-loop\verify.ps1 -GradleArgs "T060 quickstart 1-10" -TimeoutMinutes 12
Mark [x] in tasks.md; quality-loop.ps1 -Sync; HANDOFF C.
```

---

## C â€” Reviewer

```text
/caveman
/ponytail full

Reviewer. seq 025 picked T058,T059,T060,T061.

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

Fixer. seq 025.

/speckit-loop-fix

WAIT phase=fix. /caveman /ponytail full on HANDOFF.
```

---

## E â€” Auditor

```text
/caveman
/ponytail full

Auditor. seq 025.

/speckit-loop-converge

WAIT phase=converge. Next pick seq 026 (P7-US6-TEST) (-PickNext).
```

---

## Quick start (this seq)

1. **Command:** `/speckit-loop-start-all seq 025` â€” picks work, writes this file + `SEQ-025-agents.json`, **spawns five subagents**.
2. Optional manual: paste blocks **A**â€“**E** into five chats instead of subagents.
3. Parent orchestrator resumes **C** when `phase=review`, **E** when `phase=converge`.

```text
HANDOFF received â€” your loop command now. /caveman /ponytail full
```

**Generated:** 2026-12-01 16:28 +07:00