---
name: deep-code-review
description: >-
  Deep multi-aspect code review: correctness, security, architecture, Java and
  JPA standards, tests, performance, spec alignment, and lean scope. Reads
  connected code beyond the diff. Use when the user runs /deep-review, asks for
  a thorough or Claude-style code review, or wants all review skills applied.
disable-model-invocation: true
---

# Deep code review

Review like a staff engineer who will own production incidents: gather full
context, trace real data flow, then report **concrete** findings with
`file:line`, severity, impact, and the **smallest** fix. Style follows thorough
PR review (Anthropic / Claude code review): no vague “consider”, no style
nitpicks without impact.

**Output only.** Do not change code unless the user asks to fix findings next.

## 0. Scope

Resolve the review target from the user message and from `$ARGUMENTS` when
invoked via `/deep-review`:

| User intent | Diff scope |
|-------------|------------|
| (default) | `branch changes` vs merge-base with default branch (`main`) |
| `uncommitted`, `dirty`, `working tree` | Uncommitted only (staged + unstaged) |
| PR URL, PR number, branch name | Check out target if needed (stash only after user confirms), then branch changes |
| Explicit file paths | Those files vs `HEAD` or vs base when on a feature branch |

Repository path: absolute path to the git root (may be a subfolder of the
workspace).

If there is no diff, say so in one sentence and stop.

## 1. Understand the change

1. `git diff` / `git log` as needed. Summarize **what** and **why** in 2–4
   sentences (`What this change does:`).
2. List changed paths; group by layer (API, application, domain, persistence,
   config, tests, specs).
3. For every changed public method or endpoint: read **callers** and
   **callees**; grep signature or behavior changes.
4. Read related tests; note gaps before judging logic.
5. If changes touch a feature under `specs/`, skim matching user stories /
   acceptance criteria in `spec.md` and open tasks in `tasks.md`.
6. Infer expected load from README, deploy config, or constitution; state the
   assumption in the report.

## 2. Specialist passes (subagents)

Run **in parallel** when `bugbot` and `security-review` subagent types exist
(and this run is not already one of those reviewers). Otherwise perform the
equivalent review in this session using the same diff scope.

### Bugs — `review-bugbot` skill

- Launch one `bugbot` subagent (`description: "Bugbot"`, `run_in_background:
  false`) with the standard prompt shape from that skill.
- If subagents are unavailable, review for: wrong results, crashes, edge cases
  (empty, null, boundaries, time zones, concurrency), broken callers, partial
  fixes.

### Security — `review-security` skill

- Launch one `security-review` subagent (`description: "Security Review"`,
  `run_in_background: false`) with the standard prompt shape.
- If subagents are unavailable, check: injection, authZ/authN gaps, secrets,
  unsafe deserialization, missing input validation, IDOR, sensitive data in logs.

Merge subagent tables into the final report (dedupe by location + theme).

## 3. In-session deep passes (always)

Apply **only** passes relevant to touched files. Read the linked rule/skill
when that area changed.

### 3.1 Correctness and operability (ponytail-review)

Follow `ponytail-review` sections 2–3: bugs, risk, scale, missing tests, speed,
lean. Every finding needs a reproducible scenario.

### 3.2 Project quality rules

- `.cursor/rules/code-quality.mdc` — errors, security baseline, tests,
  dependencies.
- `.cursor/rules/java-standards.mdc` + `.cursor/skills/effective-java/SKILL.md`
  code review checklist for `**/*.java`.
- `.cursor/rules/architecture.mdc` + `.cursor/skills/clean-architecture/SKILL.md`
  architecture review checklist when packages, layers, or boundaries change.
- `.cursor/rules/jpa-persistence.mdc` +
  `.cursor/skills/high-performance-java-persistence/SKILL.md` when entities,
  repositories, or transactions change (N+1, fetch plans, open-in-view,
  transactions).
- `.cursor/rules/spec-driven-workflow.mdc` when spec/plan/tasks or feature
  behavior diverge.

### 3.3 Tests and CI

- New behavior without a test that would fail on regression → finding.
- Prefer one meaningful test over coverage theater.
- Note if relevant Gradle test tasks were not run (`Not checked:`).

### 3.4 Optional visuals

For large architectural or flow changes, offer `archify-pr` diagrams; do not
block the review on them.

Detailed dimension list: [checklist.md](checklist.md).

## 4. Evidence bar

Before reporting a finding:

- Point to **exact** lines; confirm the code path exists.
- State **impact** (user, data, money, security, SLO).
- Propose the **minimal** fix; prefer deletion/reuse over new layers.
- `shortcut:` / `ponytail:` comments that document a known limit are decisions,
  not findings, unless load exceeds the documented limit.

Skip: formatting-only nits, “consider refactoring” without a concrete bug or
cost.

## 5. Report format

Use this structure (Claude-style PR review: summary → findings → verdict).

```markdown
## What this change does
<2–4 sentences>

## Review coverage
<bullets: which passes ran — bugs, security, architecture, Java, JPA, spec, tests>

## Strengths
<optional; 0–3 bullets on what was done well>

## Findings

Number findings globally across severities so the user can say "fix 2 and 5".

### Must fix
<critical: correctness, security, data loss, production break at assumed load>

### Should fix
<missing tests for risky logic, real perf issues, boundary violations, harmful duplication>

### Nice to have
<small wins, clarity, minor perf>

Each finding:
**N. Short title** (`path/to/File.java:L10-L25`)
- **What:** one sentence on the code behavior.
- **Problem:** concrete failure mode or violation.
- **Fix:** smallest change (code sketch or steps).
- **If we skip it:** consequence.

## Subagent summary
| Source | Critical/High | Other |
| Bugbot | … | … |
| Security | … | … |

## Verdict
`Ship` | `Fix N, M before merge` | `Rework — see Must fix`

## Lean
`-<N> lines possible` when applicable.

## Not checked
<one line if something mattered but was out of scope>
```

If no issues after all passes:

```markdown
## What this change does
…
## Verdict
Looks good. Ship.
<one line on what was checked>
```

## 6. After the review

Do not implement fixes unless asked. If the user wants follow-up: `/ponytail`
for minimal fixes, or numbered finding fixes only.

## Examples

```text
/deep-review
/deep-review uncommitted
/deep-review feature/T042-slot-validation
/deep-review https://github.com/org/repo/pull/42
```