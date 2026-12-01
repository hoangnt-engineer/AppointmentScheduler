# Seq 007 — five Cursor sessions

**Row 007:** P2-IMPL-DOMAIN · IMPL · **T117,T018–T020** · verify: `./gradlew compileJava`  
**Status:** **CLOSED** · Ship 2026-12-01 · next **seq 008**  
**phase:** (complete — see state.json)

**Model:** Composer **2.5** (not Fast). Repo: `D:\AppointmentScheduler`.

**Rule:** No Spring in `scheduling.domain` package.

---

## A — Coordinator

```text
/caveman
/ponytail full

Coordinator. seq 007 cycle 1.

quality-loop.cmd status
/speckit-quality-loop status

No src. Orchestrate HANDOFFs only.
```

---

## B — Builder ← **DONE this batch**

```text
/caveman
/ponytail full

Builder. seq 007 T117,T018,T019,T020.

quality-loop.cmd status
verify:
.\.specify\quality-loop\verify.ps1 -GradleArgs "compileJava" -TimeoutMinutes 5
quality-loop.ps1 -Sync
HANDOFF C.
```

---

## C — Reviewer ← **RUN NEXT**

```text
/caveman
/ponytail full

Reviewer. seq 007 picked T117,T018,T019,T020.

/speckit-loop-review

phase must be review. deep-code-review branch changes. Save .specify/quality-loop/last-review.md
Should-fix logging on seq 006 already applied in SchedulingExceptionHandler.
```

---

## D — Fixer

```text
/caveman
/ponytail full

Fixer. /speckit-loop-fix

WAIT phase=fix.
```

---

## E — Auditor

```text
/caveman
/ponytail full

Auditor. /speckit-loop-converge

WAIT phase=converge. Next pick seq 008 (T023,T024,T112).
```

---

## Cycle for seq 007

1. **B** shipped domain + policy → `quality-loop.ps1 -Sync`  
2. **C** review → **E** converge → **seq 008** unit tests

```text
HANDOFF received — your loop command now. /caveman /ponytail full
```