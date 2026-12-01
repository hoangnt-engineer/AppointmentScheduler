---
name: speckit-review-remediation
description: >-
  Fix all Must-fix and Should-fix findings from a deep-code-review report using
  surgical-patch and ponytail principles; re-run tests; update quality-loop state.
  Use when /speckit-loop-fix runs or after /deep-review when the user asks to fix
  all findings.
disable-model-invocation: true
---

# Review remediation

Turn a `/deep-review` report into minimal, tested code changes. This skill is
the **Fix** role in the quality loop — not a second review pass.

## Input

- The latest deep-review report in the current chat, or
  `.specify/quality-loop/last-review.md` when present (written by
  `/speckit-loop-review`).
- `$ARGUMENTS`: optional finding numbers (`fix 1,3,5`) — default **all Must fix**
  and **all Should fix**; skip **Nice to have** unless listed.

## Workflow

1. **Read** `surgical-patch` skill behavior: narrowest layer, regression test,
   no drive-by refactors.
2. **Order fixes**: Must fix → Should fix → Nice to have (only if requested).
3. **Per finding**:
   - Re-read cited `file:line`; confirm the problem still exists.
   - Apply the smallest fix from the review (or a better minimal fix if the
     review sketch was wrong).
   - Add or adjust one test when the finding was missing coverage or a bug.
4. **Verify**: run the narrowest Gradle proof from the touched slice (same
   commands as `implementation-sequence.md` verify column when tasks are known).
5. **Update state** (quality loop only):
   - `review.open_must_fix` → clear resolved ids
   - `review.round` += 1
   - If `review.round` >= `review.max_rounds` and Must fix remain → set
     `phase=blocked` via `quality-loop.ps1 -SetPhase blocked` and stop with
     escalation message.
   - Else `quality-loop.ps1 -SetPhase review` for re-review.

## Output

```markdown
## Remediation summary
- Fixed: #1, #2, …
- Skipped: … (with reason)
- Tests run: …
- Next: re-run /deep-review or /speckit-loop-review
```

## Do not

- Rewrite unrelated files or satisfy converge gaps here (that is
  `/speckit-converge` + `/speckit-implement`).
- Close the review loop without running tests when main or test code changed.