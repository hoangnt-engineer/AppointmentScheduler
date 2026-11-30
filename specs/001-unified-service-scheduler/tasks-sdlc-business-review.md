# SDLC & business scope review — all tasks (T001–T118)

**Date**: 2026-11-30 (revised) · **Tasks**: 117 active (**T097** reserved, **T098** design done) · **Constitution**: [.specify/memory/constitution.md](../../.specify/memory/constitution.md)

**Related**: [tasks.md](./tasks.md) · [business-slices.md](./business-slices.md) · [skill-test-coverage.md](./skill-test-coverage.md)

---

## 1. SDLC mapping

| SDLC phase | Task IDs | Notes |
|------------|----------|--------|
| **0. Requirements gate** | **T086**, **T115** | Phase 0 in `tasks.md` |
| **1. Environment** | T001–T008 | INFRA |
| **2. Data / domain** | T009–T022, T112 | INFRA + IMPL + TEST |
| **3. Build by story** | T026–T075, T087–T114 | TEST → IMPL → VERIFY |
| **4. System test** | **T056**, **T060** (after **T115**) | SC-004 |
| **5. Release docs** | T050–T054, T052, T076 | T076 before T056 |
| **6. Operate / CI** | T055, T058, T080, T082–T084 | |
| **7. Enhance** | P4, discovery, shop, backlog | Optional |

---

## 2. Improvements applied (2026-11-30)

| ID | Change |
|----|--------|
| F1 | **T086** moved to **Phase 0** |
| F2–F3 | **T077**, **T078** moved to **Phase 3** US1 tests |
| F4 | **T076** moved to **Phase 5** before **T056** |
| F5 | **T067** → VERIFY only; **T009** owns `CANCELLED` |
| F6 | **Phase 13** reordered: T099 → T100 → T101 → T105 → T102 → T103 |
| F7 | **T098** marked `[x]` (gateway doc committed) |
| F8 | **T115** GATE for security-auth + deliverables before **T056** |
| F9 | **S21c** Keyloop yes (prior fix) |

---

## 3. Task inventory by track

| Track | Count (approx.) |
|-------|-----------------|
| INFRA | 32 |
| IMPL | 38 |
| TEST | 28 |
| VERIFY | 7 |
| DOC | 10 open + T098 done |
| GATE | 2 (T086, T115) |

---

## 4. Keyloop path (current)

```text
T086 → T001–T025 → T026–T078,T113 (TEST) → T033–T040 (IMPL) → T041
→ T042–T114 (TEST) → T046–T048 → T049
→ T050–T055 → T076 → T115 → T056
```

---

## 5. FR / SC → TEST (unchanged)

See prior review §6 in git history; primary map in [skill-test-coverage.md](./skill-test-coverage.md) for SK-*.

---

## 6. Verdict

| Dimension | Status |
|-----------|--------|
| Business scope | **Complete** |
| SDLC / phase layout | **Aligned** with execution order |
| Task hygiene | **Addressed** |

Maintain [tasks.md](./tasks.md) as source of truth; run **T085** after edits.