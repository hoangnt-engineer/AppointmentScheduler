# Seq 005 — five Cursor sessions (live)

**Row 005:** P2-INFRA-JPA · INFRA · **T012–T017** · verify: app context loads  
**Now:** T012 `[X]` · **picked:** T013,T014,T015,T016,T017 · **phase:** `implement` · **agent_command:** `/speckit-loop-implement`

**Model every chat:** Composer **2.5** (not Fast).

---

## A — Coordinator

```text
/caveman
/ponytail full

Coordinator. D:\AppointmentScheduler. seq 005 cycle 1.

/speckit-quality-loop status
quality-loop.cmd status

Only coordinate. No src.
```

---

## B — Builder ← **RUN NOW**

```text
/caveman
/ponytail full

Builder. D:\AppointmentScheduler. Composer 2.5.

phase=implement. picked T013,T014,T015,T016,T017. seq 005 P2-INFRA-JPA INFRA.

/speckit-loop-implement

Rules: speckit-implement + ponytail. data-model.md entities. [P] parallel allowed for T013-T015. T017 repos. Mark [X]. Verify: ./gradlew test or boot context per row 005. -SetPhase review. HANDOFF → C.
```

---

## C — Reviewer

```text
/caveman
/ponytail full

Reviewer. D:\AppointmentScheduler.

/speckit-loop-review

Status via quality-loop.cmd status. phase≠review → WAITING only.
```

---

## D — Fixer

```text
/caveman
/ponytail full

Fixer. D:\AppointmentScheduler.

/speckit-loop-fix

WAIT until phase=fix.
```

---

## E — Auditor

```text
/caveman
/ponytail full

Auditor. D:\AppointmentScheduler.

/speckit-loop-converge

WAIT until phase=converge.
```

---

## HANDOFF

```text
HANDOFF received — your loop command now. /caveman /ponytail full
```