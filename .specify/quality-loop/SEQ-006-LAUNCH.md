# Seq 006 — five Cursor sessions

**Row 006:** P2-IMPL-WEB-SEC · IMPL · **T021–T022** · verify: JWT 401 / ProblemDetail  
**Status:** T021,T022 `[x]` · **phase:** `review` · **agent_command:** `/speckit-loop-review`

**Model:** Composer **2.5** (not Fast). Repo: `D:\AppointmentScheduler`.

**Pre-IT:** `docker pull postgres:16-alpine` once.

---

## A — Coordinator

```text
/caveman
/ponytail full

Coordinator. seq 006 cycle 1. phase=review.

quality-loop.cmd status
/speckit-quality-loop status

No src. Orchestrate HANDOFFs only.
```

---

## B — Builder

```text
/caveman
/ponytail full

Builder. seq 006 T021,T022.

quality-loop.cmd status
phase≠implement|pick → WAITING only.

If already [x]: confirm verify only:
.\.specify\quality-loop\verify.ps1 -GradleArgs "test --tests com.appointmentscheduler.scheduling.WebSecurityJwtIT" -TimeoutMinutes 12
Then STOP (review owns phase).
```

---

## C — Reviewer ← **RUN NOW**

```text
/caveman
/ponytail full

Reviewer. seq 006 picked T021,T022.

/speckit-loop-review

phase must be review. deep-code-review branch changes. Save .specify/quality-loop/last-review.md
Must fix → phase fix HANDOFF D; else converge HANDOFF E.
```

---

## D — Fixer

```text
/caveman
/ponytail full

Fixer. /speckit-loop-fix

WAIT phase=fix. /caveman /ponytail full on HANDOFF.
```

---

## E — Auditor

```text
/caveman
/ponytail full

Auditor. /speckit-loop-converge

WAIT phase=converge. Then append-only converge; next pick seq 007.
```

---

## Cycle for seq 006 (this turn)

1. **C** now → **E** (converge) — Builder already shipped  
2. **E** → next **seq 007** (domain T117,T018–T020)

```text
HANDOFF received — your loop command now. /caveman /ponytail full
```