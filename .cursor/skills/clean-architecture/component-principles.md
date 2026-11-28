# Component Principles (Chapters 12–14)

## Chapter 12: Components

### Principle
A **component** is the smallest unit of deployment (e.g., `.jar`, `.gem`, `.dll`, npm package). Well-designed components can be deployed independently and therefore developed independently.

### Why
Historically, slow linking forced monolithic compilation or fixed memory layouts. Once linking speeds shrank to seconds in the mid-1990s, dynamically loadable shared libraries and plugin architectures became practical—turning clean component boundaries into true deployment boundaries.

### How to apply
Treat components as versioned deployment and compilation boundaries rather than arbitrary source folders.

### Example
Separating core application code from plugin JARs/DLLs/packages so plugins compile and deploy independently.

### Pitfalls
- Assuming subdirectories inside one build unit automatically confer independent deployability without controlling component dependencies.

---

## Chapter 13: Component Cohesion (REP, CCP, CRP)

Three competing principles govern which classes belong in the same component:

### REP: Reuse/Release Equivalence Principle

#### Principle
**The granule of reuse is the granule of release.** Classes grouped for reuse must share a common theme and be released together with version numbers and release tracking.

#### Why
Consumers only reuse components with tracked versions and release notes so they can judge compatibility and choose when to upgrade.

#### How to apply
Group cohesive classes meant for shared consumption into a versioned release unit with explicit release documentation.

#### Pitfalls
- Reusing unversioned code or dumping unrelated classes into a single release.

---

### CCP: Common Closure Principle

#### Principle
Gather into components those classes that **change for the same reasons and at the same times**. Separate classes that change for different reasons or at different times.

#### Why
CCP is SRP at the component level. For most applications, maintainability matters more than reuse: when requirements change, edits should touch only one component so only one component needs rebuilding, retesting, and redeploying. CCP also gives OCP practical leverage by strategically closing components against the most common change axes.

#### How to apply
Co-locate classes belonging to the same functional area/actor change axis inside one component.

#### Pitfalls
- Splitting tightly co-changing classes across many packages so every small feature forces multi-package releases.

---

### CRP: Common Reuse Principle

#### Principle
**Do not force users of a component to depend on things they do not need.**

#### Why
Depending on one class in a component creates a release dependency on the entire component. Any change to unused classes forces downstream users to recompile, retest, and redeploy. (For example, a container and its iterator belong together because they are reused together.) CRP is the generalized form of ISP.

#### How to apply
Keep components focused so consumers actually use the classes bundled together; split out unrelated utilities or heavy dependencies.

#### Pitfalls
- Creating giant `common` / `utils` modules that force every service to upgrade whenever an unrelated helper changes.

---

### Balancing the Cohesion Tension Triangle

#### Principle
REP and CCP expand components; CRP shrinks them. The optimal balance shifts with project maturity.

| Ignored Principle | Consequence |
|---|---|
| Drop **CCP** (keep REP + CRP) | Small changes touch too many components |
| Drop **CRP** (keep REP + CCP) | Too many unnecessary releases for consumers |
| Drop **REP** (keep CCP + CRP) | Component becomes hard to reuse |

#### How to apply
- Start new, fast-evolving projects leaning toward **CCP** (favoring local changeability over premature reuse).
- Shift toward **REP** and **CRP** as the project matures and external teams/repositories reuse components.

#### Example
Grouping comparison:
- **Bad**: One `common` package holding date utils, Kafka helpers, Prisma extensions, shared DTOs, and module constants -> violates CRP (date-util users redeploy when Kafka changes) and CCP (unrelated change reasons).
- **Good (mature multi-repo)**: Split `@org/date`, `@org/kafka`, `@org/prisma-ext` with independent semantic versions (REP + CRP).
- **Best (early/single repo)**: Group by domain module (CCP); extract versioned packages only when another repository genuinely reuses them.

#### Pitfalls
- Designing a static component layout up front; component structure follows how code is developed and reused, not just what it computes.

---

## Chapter 14: Component Coupling (ADP, SDP, SAP)

### ADP: Acyclic Dependencies Principle

#### Principle
**Allow no cycles in the component dependency graph.** Component dependencies must form a directed acyclic graph (DAG).

#### Why
Cycles create the "morning-after syndrome" (another developer's late-night edit breaks your build) and turn cyclical components (`Entities -> Authorizer -> Interactors -> Entities`) into one giant logical component: everyone must synchronize exact versions, and unit testing a core component forces building everything in the cycle.

#### How to apply
- Release components independently with version numbers so downstream consumers upgrade deliberately instead of relying on painful weekly big-bang integrations.
- Break any cycle using one of two techniques:
  1. **Apply DIP**: Place an interface in the protected component (`Entities`) and have the outer component (`Authorizer`) implement it.
  2. **Create a new component**: Move shared classes into a separate component that both components depend on.
- Let component structure evolve bottom-up as dependencies stabilize—never design the full component graph top-down before code exists.

#### Example
Acyclic DAG: `Main -> {View, Presenters, Controllers, Authorizer, Database}`, `View -> Presenters -> Interactors -> Entities`, `Controllers -> Interactors`, `Authorizer -> Interactors`, `Database -> Interactors & Entities`. Releases proceed bottom-up (`Entities` first, `Main` last). If `User` in `Entities` needs `Permissions` in `Authorizer`, break the resulting cycle by adding a permission interface inside `Entities`.

#### Pitfalls
- Using `forwardRef()` / circular module imports instead of fixing the dependency cycle.
- Needing a huge stack of unrelated libraries just to unit test a small domain module (a classic symptom of a hidden cycle).

---

### SDP: Stable Dependencies Principle

#### Principle
**Depend in the direction of stability.** Stability means "hard to change" (many dependents, few dependencies), not "infrequently changed."

Metric — **Instability (`I`)**:
```text
I = Fan-out / (Fan-in + Fan-out)     (0 <= I <= 1)
```
- `Fan-in`: external classes depending on classes inside this component.
- `Fan-out`: classes inside this component depending on external classes.
- `I = 0`: maximally stable (responsible, independent). `I = 1`: maximally unstable (irresponsible, dependent).

#### Why
If a stable component (`I ≈ 0`) depends on a flexible, frequently changing component (`I ≈ 1`), every change to the flexible component ripples through the stable component and all its dependents.

#### How to apply
Draw unstable components at the top and stable components at the bottom; **every dependency arrow must point downward (`I` strictly decreasing)**. Fix upward arrows using DIP: extract interface `US` into a new stable component `UServer` (`I = 0`) and have the flexible component `C` (`I = 1`) implement `US`.

#### Example
A component with `Fan-in = 3`, `Fan-out = 1` has `I = 1 / (3 + 1) = 0.25`. If `Stable` (`U`) directly imports `Flexible` (`C`), move an interface `US` into `UServer` (`I = 0`) so both `Stable` and `Flexible` point to `UServer`.

#### Pitfalls
- Confusing "rarely edited" with structural stability (like a coin balanced on edge—untouched yet fragile).

---

### SAP: Stable Abstractions Principle

#### Principle
**A component should be as abstract as it is stable.** High-level policies live in stable components (`I -> 0`), so those components must use abstract classes/interfaces (`A -> 1`) to stay extensible (OCP). Together, **SDP + SAP = DIP for components**.

Metrics:
- **Abstractness (`A`)**: `A = Na / Nc` (`Na` = abstract classes/interfaces, `Nc` = total classes; `0 <= A <= 1`).
- **Distance from the Main Sequence (`D`)**: `D = |A + I - 1|` (`D = 0` sits on the ideal line from `(0,1)` to `(1,0)`; `D = 1` is maximally distant).

#### Why
- **Zone of Pain** (near `I = 0, A = 0`): heavily depended-upon concrete code—hard to change, impossible to extend via polymorphism (e.g., volatile database schemas). Truly static types like `String` sit here numerically without pain only because they never change.
- **Zone of Uselessness** (near `I = 1, A = 1`): orphaned abstractions that nothing implements or uses.

#### How to apply
Compute `I`, `A`, and `D` per component/module; track mean/variance of `D` across the system and watch release-over-release spikes (e.g., investigating components exceeding `D > 0.1` or > 1 standard deviation from mean). Automate cycle and metric checks in CI:
```bash
npx depcruise src --metrics --output-type metrics
npx madge --circular --extensions ts src
```

#### Example
Illustrative 7-module calculation (`action-plans-app`: `Fan-in = 3, Fan-out = 6 => I = 0.67`; `Na = 6, Nc = 20 => A = 0.30`; `D = |0.30 + 0.67 - 1| = 0.03`):

| Module | Fan-in | Fan-out | I | Nc | Na | A | D = \|A+I-1\| | Assessment |
|---|---|---|---|---|---|---|---|---|
| `shared-kernel` | 9 | 0 | 0.00 | 12 | 4 | 0.33 | 0.67 | Stable & mostly concrete; acceptable only if rarely changed (like `String`) |
| `domain-ports` | 8 | 2 | 0.20 | 15 | 12 | 0.80 | 0.00 | On Main Sequence |
| `action-plans-app` | 3 | 6 | 0.67 | 20 | 6 | 0.30 | 0.03 | Healthy |
| `appeals-app` | 2 | 6 | 0.75 | 14 | 2 | 0.14 | 0.11 | Acceptable |
| `infra-prisma` | 0 | 7 | 1.00 | 18 | 0 | 0.00 | 0.00 | Concrete & maximally unstable (outer adapter) |
| `infra-kafka` | 0 | 3 | 1.00 | 5 | 0 | 0.00 | 0.00 | Concrete & maximally unstable |
| `api-http` | 0 | 8 | 1.00 | 16 | 0 | 0.00 | 0.00 | Concrete & maximally unstable |

SDP check along dependency path: `api-http` (1.00) -> `action-plans-app` (0.67) -> `domain-ports` (0.20) -> `shared-kernel` (0.00). Strictly decreasing.

#### Pitfalls
- **Metric worship**: Metrics are heuristic clues to investigate (`"is shared-kernel volatile?"`), never hard KPIs.
