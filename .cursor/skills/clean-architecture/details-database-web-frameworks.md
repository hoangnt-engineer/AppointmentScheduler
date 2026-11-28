# Details: Database, Web, Frameworks, Package Structure, and Archaeology (Chapters 30–34, Appendix A)

## Chapter 30: Database Is a Detail

### Principle
The **data model** (business data structure) is architecturally important; the **database** (tables, rows, SQL, disk vs. memory engine) is an outer-ring detail ("like a doorknob").

### Why
Relational databases exist to mitigate slow spinning-disk mechanics via indexes, caches, and query optimization; in RAM, we naturally use lists, trees, and hash tables. Passing ORM rows/tables throughout the application binds use cases, business rules, and UI to relational schemas.

### How to apply
Confine table schemas, SQL, and mappers to outer-ring gateway adapters; keep storage performance optimizations encapsulated inside the data-access layer. When customer/market requirements demand an RDBMS alongside an existing storage engine, attach it via a narrow access boundary instead of rewriting the core.

### Example
In Martin's late-1980s system using fast random-access tree/linked-list files, new marketing leadership demanded an RDBMS to satisfy customer checklists. The architectural solution: attach an RDBMS alongside the existing engine behind a narrow access interface rather than discarding the core data structures.

### Pitfalls
- Letting framework ORM objects flow into use cases, entities, or UI layers.

---

## Chapter 31: Web Is a Detail

### Principle
Web is a GUI delivery mechanism, and GUI is a detail. Web architecture simply reflects the decades-long pendulum swinging between centralized servers and terminal/edge computation (mainframes -> client-server -> thin browsers -> applets/Ajax -> server-side Node JS).

### Why
Browser interactions are chatty and UI-specific; designing core business rules around web mechanics breaks whenever delivery channels change.

### How to apply
Do not force low-level UNIX-style device uniformity onto chatty browser UIs; instead, draw the abstraction boundary **at the use-case boundary**, packaging assembled inputs and outputs into plain device-independent data structures.

### Example
Company Q redesigned a desktop personal-finance application to mimic browser page flows; users disliked it and forced a rollback across releases—the underlying flaw was coupling business rules to the UI paradigm.

### Pitfalls
- Modeling domain entities or use cases around HTTP semantics, web pages, or multi-step browser flows.

---

## Chapter 32: Frameworks Are Details

### Principle
Framework adoption is an **asymmetric marriage**: you take on heavy coupling (base classes, annotations, generated types in domain objects), while framework authors owe you nothing and benefit from lock-in.

### Why
Framework lock-in breaks the Dependency Rule, fights you once the product outgrows framework assumptions, forces unwanted upgrades or drops needed features, and prevents migrating to better tools.

### How to apply
- **"Date frameworks before marrying them."** Keep frameworks behind outer adapters.
- Never inherit framework base classes or place annotations (`@Autowired`, NestJS decorators, Prisma types) inside Entities or Use Cases; inject dependencies in `Main`.
- Consciously "marry" only truly stable foundations (such as the language standard library).

### Example
Framework-free Entity vs. outer Mapper (`ts`):
```ts
// Clean Entity: zero NestJS decorators, zero Prisma types
export class ActionPlan {
  private constructor(readonly id: bigint, private status: ActionPlanStatus, private approvedBy?: string) {}
  approve(by: string) {
    if (this.status !== 'SUBMITTED') throw new InvalidTransition(this.status, 'APPROVED');
    this.status = 'APPROVED'; this.approvedBy = by;
  }
}
// Outer Mapper (only file importing @prisma/client): Prisma row <-> ActionPlan
```

### Pitfalls
- Decorating domain entities with ORM/DI/validation metadata or subclassing framework base classes.

---

## Chapter 33: Case Study: Video Sales

### Principle
Decompose systems along two orthogonal axes: **actors** (SRP: different reasons to change) and **policy levels** (Dependency Rule: different rates of change).

### Why
Once actor and level boundaries are clean, how classes are bundled into deployment units (e.g., 5 JARs vs. 2 JARs) becomes a late, reversible packaging choice.

### How to apply
1. Identify distinct actors (Viewer, Purchaser, Author, Admin) so changes for one actor never impact others.
2. Separate abstract shared use cases (e.g., abstract `View Catalog`) from actor-specific specializations (Viewer vs. Purchaser).
3. Structure components across `Views -> Presenters -> Interactors <- Controllers`, keeping abstract `Catalog View` / `Catalog Presenter` separated cleanly.

### Example
Component direction: control flows `Controller -> Interactor -> Presenter -> View`; source dependencies point `View -> Presenter -> Interactor <- Controller`, enabling flexible packaging (e.g., merging `Views + Presenters` into one deployable unit and `Interactors + Controllers` into another, or keeping 5 separate units).

### Pitfalls
- Locking JAR/package/service boundaries upfront before separating actor and level axes.

---

## Chapter 34: The Missing Chapter (Simon Brown)

### Principle
**"The devil is in the implementation details."** Package layout and access modifiers determine whether compiler/tooling actually enforces architectural boundaries. **Organization is not encapsulation.**

### Why
If all classes and interfaces are `public`, *Package by layer*, *Package by feature*, and *Ports and adapters* compile with identical dependency graphs—nothing stops `OrdersController` from bypassing `OrdersService` (and its authorization checks) to inject `OrdersRepository` directly (**relaxed layered architecture**).

### How to apply
Compare package strategies for `OrdersController`, `OrdersService`, `OrdersServiceImpl`, `OrdersRepository`, `JdbcOrdersRepository`:

| Strategy | Must Be `public` | Compiler Blocks Controller -> Repository? | Notes |
|---|---|---|---|
| **Package by layer** (`web`, `service`, `data`) | `OrdersService`, `OrdersRepository` | No | Does not scream domain; splits one use case across 3 packages |
| **Package by feature** (`orders`) | `OrdersController` | Yes, but locks data access away from other features | Weak internal boundary between domain and persistence |
| **Ports and adapters** (`web`, `domain`, `data`) | `OrdersService`, `Orders` | No | Domain-named ports, yet `Orders` port remains `public` |
| **Package by component** (`orders` bundling logic + persistence) | Only `OrdersComponent` | **Yes** | Bundles `OrdersComponentImpl`, `OrdersRepository`, `JdbcOrdersRepository` package-private behind one public facade/port |

Other enforcement mechanisms:
- **Module systems** separating `public` vs. `published` (OSGi, Java 9).
- **Separate build trees** (`web` and `persistence` depend on `domain` at compile time).
- **TypeScript / NestJS equivalent** (since TS lacks package-private): export only use cases via module `index.ts`, block deep imports with ESLint (`no-restricted-imports`, `eslint-plugin-boundaries`) or `dependency-cruiser`, and restrict NestJS `@Module({ exports })` to published DI providers.

### Example
In **Package by component**, `web/OrdersController` depends only on `public orders/OrdersComponent`; `OrdersComponentImpl`, `OrdersRepository`, and `JdbcOrdersRepository` stay package-private inside `orders/`, causing any direct controller reference to `OrdersRepository` to fail compilation.

### Pitfalls
- Making every Java/TS symbol `public` by habit, turning packages into cosmetic folders.
- **The Périphérique trap** (Paris ring road): splitting only two build trees (`domain` and `infrastructure`) still allows controllers and repositories inside `infrastructure` to call each other directly, bypassing `domain`.

---

## Appendix A: Architecture Archaeology

### Principle
Across 45 years of real systems (1970s–1990s), the same structural principles determine success or failure regardless of stack.

### Why
Technology changes rapidly, yet forgetting boundary isolation, configuration over forks, or proportionality repeatedly destroys maintainability.

### How to apply
Core empirical lessons from Martin's project history:
- **Isolate hardware, devices, and databases behind interfaces**: *Union Accounting (1971)* isolated character I/O and entry jump in assembler; *SAC (1976)* scattered modem bit logic across 60k lines; *VRS (1980s)* scattered UNIFY SQL across C, making DB migration fail.
- **Design clean boundaries and plugin vectors**: *4-TEL (1976–88)* kept measurement at remote units and analysis on host across 300-baud lines, plus 32 independent plugin files with vector tables for over-the-phone patching; *Craft Dispatch (mid-80s)* externalized state machines in text files (OCP).
- **Match architecture to scale & keep code clean**: *Laser Trim (1973)* lacked boundaries; *SAC dispatch* became unmaintainable due to cryptic code despite high business value; *Rational ROSE (1990s)* aligned dependencies with control flow and over-layered a slow intrusive OODB.
- **Process and evolution**: *Deep Thought* rewrite never caught the maintained legacy system; *European fork* diverged irreversibly (use config, not forks); *pCCU* delayed obvious boundaries until forced into a 1-month crunch; *Clear Communications (1988–90)* burned 70–80h/week with zero architectural time; *ETS (early 90s)* built a 45k-line "reusable framework" unusable by the second app (build frameworks *with* multiple real apps, not beforehand).

### Example
Contrast *4-TEL* (32 independent vector-table plugin modules enabling live phone-line patches) with *VRS* (UNIFY SQL embedded everywhere doomed database replacement when the vendor stopped development).

### Pitfalls
- Attempting big rewrites, forking codebases for variants, sacrificing structure for crunch hours, or building generic frameworks divorced from real consumers.
