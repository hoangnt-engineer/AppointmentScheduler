# Introduction and Software Values (Chapters 1–2)

## Chapter 1: What Are Design and Architecture?

### Principle
Design and architecture are one continuous spectrum of decisions—low-level details serve high-level structure. The goal of software architecture is to minimize the human effort required to build and maintain the system over its lifetime.

### Why
Architecture quality is measured by whether the 100th feature costs roughly the same effort as the 10th. In Jason Gorman's real-company case study, headcount rose rapidly and monthly payroll reached $20M by release 8, while lines of code hit an asymptote, developer productivity dropped toward zero by release 4, and the cost per line of code increased 40x from release 1 to release 8.

### How to apply
- Track engineering effort per delivered feature across releases; rising effort signals failing architecture even if the system still runs.
- Reject two common lies: "ship first, clean later" (market pressure never subsides, so "later" never comes) and "dirty code is faster in the short term" (clean work is faster across all timeframes).
- Prefer continuous incremental improvement over big rewrites.

### Example
In Jason Gorman's Roman Numeral experiment (six 30-minute sessions over 6 days, alternating TDD on days 1, 3, 5 and non-TDD on days 2, 4, 6):
- Both approaches showed a learning curve across days.
- TDD days were ~10% faster on average, and the slowest TDD day was still faster than the fastest non-TDD day.

### Pitfalls
- **The big rewrite trap**: Rewriting from scratch out of frustration fails because the same overconfidence that created the original mess reproduces an identical mess in the rewrite; change the engineering discipline instead.

---

## Chapter 2: Two Values of Software

### Principle
Software provides two values: **behavior** (making machines meet current requirements and fixing bugs) and **structure/architecture** (keeping software easy to change). Structure is the greater value. The difficulty of a change must be proportional to its **scope**, not its **shape**.

### Why
A program that runs perfectly today but cannot be changed becomes useless when requirements shift; a buggy program that is easy to change can be fixed and stays valuable over time. When a system's "shape" clashes with incoming requirement shapes, small features feel like forcing square pegs into round holes, making year 2 costlier than year 1 and year 3 costlier than year 2.

In the Eisenhower Matrix, behavior is urgent (often Quadrant 1 or 3), whereas architecture is Quadrant 2 (**important, not urgent**). Business stakeholders naturally push urgent items; no one except the development team protects structure.

### How to apply
- Keep architecture minimally biased toward any single request "shape" so small-scope changes stay localized.
- Act as an equal stakeholder: make structural cost visible and actively defend Quadrant 2 architectural work against purely urgent Quadrant 3 feature requests.

| | Urgent | Not Urgent |
|---|---|---|
| **Important** | 1. Urgent and important | 2. Important, not urgent: **Architecture** |
| **Not Important** | 3. Urgent, not important: many features | 4. Neither |

### Example
**Scope vs. shape**: Adding a "rejection reason" field to an action plan is a small-scope requirement. If that single field forces edits across controller, service, 3 queries, mapper, DTO, Kafka event, and 2 database tables, the system has the wrong shape—one concept's logic is scattered everywhere.

### Pitfalls
- Treating behavior as the developer's sole job and allowing Quadrant 3 features to starve Quadrant 2 architecture until change cost exceeds business value.
