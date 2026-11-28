# Core Architecture, Boundaries, and Clean Architecture (Chapters 15–22)

## Chapter 15: What Is Architecture?

### Principle
Architecture is the system's shape—how it is divided into components, arranged, and wired—to ease **development, deployment, operation, and maintenance**. The strategy is to keep options open by separating **Policy** (valuable business rules) from **Details** (I/O devices, DB, web, frameworks, DI) and **maximizing the number of decisions not made**.

### Why
Badly architected systems often run fine; their pain appears in development bottlenecks, risky deployments, tedious "spelunking" during maintenance, and regression bugs. Deferring detail choices yields better decisions later using real measurements and prototypes.

### How to apply
- Address four operational dimensions:
  - **Development**: Align component boundaries with team structure (Conway's Law: a 5-person monolith needs little formal split; 5 teams of 7 need stable interfaces).
  - **Deployment**: Target single-action deployment; avoid premature multi-service wiring/startup dependencies.
  - **Operation**: Make use cases explicit in the code structure (hardware scaling is cheaper than developer hours).
  - **Maintenance**: Reduce time spent locating code and risk of breaking unrelated parts.
- Even if a DB or framework is pre-chosen, treat it as unchosen and replaceable behind interfaces.

### Example
- **Device independence (1960s)**: Abstracting card readers and magnetic tape in the OS allowed printing to spool onto tape and run five offline printers 24/7 without changing policy code (where Martin places OCP's origin).
- **Physical disk addressing (1970s)**: Instead of hardcoding 25MB disk cylinder/head/sector coordinates throughout payroll rules, wrapping relative sector addressing in one small helper isolated policy from disk geometry.

### Pitfalls
- Letting early infrastructure choices (ORM, cloud vendor, transport protocol) dictate business rule design.

---

## Chapter 16: Independence

### Principle
Decouple along two dimensions—**horizontal layers** (UI, application-specific rules, domain-wide rules, database) and **vertical use cases**—using the cheapest **decoupling mode** that satisfies current requirements.

### Why
Use cases (e.g., adding vs. deleting an order) evolve at different speeds and for different reasons. Vertical separation keeps adding new use cases from destabilizing existing ones, while avoiding premature distributed-system overhead.

### How to apply
1. Slice vertically per use case across all layers (UI, rules, DB queries).
2. Choose the lightest sufficient **decoupling mode**—design cleanly enough to promote to services later, but stay in one process as long as possible:
   - **Source-level (Monolith)**: Controlled source dependencies, single process, function calls (cheapest).
   - **Deployment-level**: Independent binaries (`.jar`, `.gem`, `.dll`) in one process (medium cost).
   - **Service-level**: Network packets only; only data structures cross boundaries (most expensive).
3. Separate **real duplication** (merge it) from **accidental duplication** (keep separate; e.g., copy DB record fields into a separate UI view model rather than pushing DB rows to the UI).

### Example
Layers vs. vertical slice:
- Horizontal layers: `UI` -> `Application-specific business rules` -> `Domain-wide business rules` -> `Database`.
- Vertical use-case slice: `AddOrder` has its own UI, rules, and DB access separate from `DeleteOrder`.

### Pitfalls
- Defaulting to microservices ("micro" services remain coarse-grained and costly) or reusing ORM/DB records as UI DTOs because fields match today.

---

## Chapters 17–18: Boundaries and Boundary Anatomy

### Principle
Draw architectural boundaries between what matters (**business rules**) and what does not (**GUI, DB, frameworks**) so outer details act as **plugins** into the core. Manage source-code dependencies across runtime call boundaries: **runtime data flows outward/inward as needed, but source dependencies point strictly inward**.

### Why
Coupling to premature technical choices drains human effort. At runtime, crossing an in-process boundary is just a function call; structurally, source dependencies dictate build coupling, testing isolation, and plugin asymmetry (like ReSharper depending on Visual Studio—VS can disable ReSharper, not vice versa).

### How to apply
- Draw boundaries along SRP axes of change (`GUI -> BusinessRules -> DatabaseInterface <- DatabaseAccess -> Database`; the boundary cuts the inheritance arrow right below `DatabaseInterface`).
- Match boundary strength to actual runtime/organizational needs:
  1. **Source-level monolith**: Invisible at deployment; relies on dynamic polymorphism; frequent calls are cheap.
  2. **Deployment component**: `.jar`/`.dll` inside one process.
  3. **Thread**: *Not* a boundary—only an execution scheduling tool.
  4. **Local process**: Isolated memory via sockets/queues; avoid chatty calls; high-level code never names low-level process addresses.
  5. **Service**: Strongest boundary (10s of ms to seconds latency); high-level code never embeds service URIs.
- Ensure runtime data flow (`HTTP -> Use case -> DB`) has inverted source dependencies (`HTTP adapter -> Use case <- DB adapter`).

### Example
- **Anti-example (Company P)**: Unnecessary 3-tier serialization on single-machine deployments turned a 1-field edit into updates across 3 executables, 3 business objects, 4 messages, and 8 handlers.
- **Anti-example (Company W)**: Premature SOA forced registry lookups, fabricated `CreateContact` fields, `UpdateContact`, message bus, and BPEL server just to test contact creation.
- **Success (FitNesse)**: Abstracted storage behind `WikiPage` (`find`, `fetch`, `save`) -> `MockWikiPage` (3 months building HTML conversion) -> `InMemoryPage` (1 year of feature work) -> `FileSystemWikiPage` (deferred MySQL indefinitely; a customer implemented `MySqlWikiPage` in 1 day and later dropped it).

### Pitfalls
- Treating threads as architectural boundaries, splitting single-host tiers with remote marshalling, or importing `DatabaseAccess` inside `BusinessRules`.

---

## Chapter 19: Policy and Level

### Principle
**Level** is distance from system inputs and outputs. High-level policies sit farthest from I/O; low-level policies sit closest to I/O. **Source dependencies must follow level, not runtime data flow.**

### Why
High-level business policies change rarely and for critical reasons; low-level I/O devices change frequently for trivial reasons.

### How to apply
Group policies sharing change causes and rates into components arranged as a DAG, inverting dependencies from I/O devices up toward higher-level policies via interfaces owned by the high-level component.

### Example
Encryption policy owning its I/O abstractions (`ts`):
```ts
// Bad: high-level policy depends directly on low-level I/O
function encrypt() { while (true) writeChar(translate(readChar())); }

// Good: Encryption (high level) defines CharReader/CharWriter; ConsoleReader/ConsoleWriter implement them
interface CharReader { read(): string | null }
interface CharWriter { write(c: string): void }
class Encrypt {
  constructor(private r: CharReader, private w: CharWriter, private table: Map<string, string>) {}
  run() { for (let c = this.r.read(); c !== null; c = this.r.read()) this.w.write(this.table.get(c) ?? c); }
}
```

### Pitfalls
- Drawing source dependencies along the I/O data pipeline (`Input -> Policy -> Output`).

---

## Chapter 20: Business Rules

### Principle
Separate **Entities** (critical business rules and data that exist even without software) from **Use Cases** (application-specific automation rules orchestrating Entities). **Use Cases depend on Entities; Entities never know Use Cases exist.**

### Why
Entities represent general enterprise truth and sit at a higher level (farther from I/O) than Use Cases. Separate **Request and Response models** protect Use Cases from framework types and prevent Entities from leaking outward.

### How to apply
- Keep Entities pure (no DB, UI, or framework references; Entities do not even strictly have to be classes).
- Express Use Cases as orchestrators taking plain Request models, calling Entities, and producing plain Response models.

### Example
Pure Entity and plain Request/Response models (`ts`):
```ts
export class Loan {
  constructor(private principal: number, private rate: number, private period: number) {}
  makePayment(amount: number) { this.principal -= amount - this.applyInterest(); }
  applyInterest() { return this.principal * this.rate; }
  chargeLateFee(fee: number) { this.principal += fee; }
}

// Correct: plain data structures
export interface CreateLoanRequest { customerId: string; amount: number; termMonths: number; }
export interface CreateLoanResponse { loanId: string; monthlyPayment: number; }
// Bad: CreateLoanRequest extends HttpRequest or embeds a Loan entity reference
```

### Pitfalls
- Passing HTTP requests, ORM models, or Entity instances directly inside Request/Response models (violates SRP/CCP and causes bloated data transfer and branching).

---

## Chapter 21: Screaming Architecture

### Principle
Top-level directory structure should "scream" the **domain purpose** of the system (e.g., `deviations/`, `action-plans/`, `appeals/`), not the framework (`controllers/`, `services/`, `repositories/`, `dto/`).

### Why
Frameworks are replaceable tools and the web is just a delivery I/O mechanism. Architecture must allow unit testing all use cases without starting a web server or database.

### How to apply
Name top-level packages/modules after domain concepts and use cases; defer delivery and persistence decisions; inspect frameworks skeptically to keep them confined at the edges.

### Example
- **Framework-screaming**: `src/controllers/`, `src/services/`, `src/repositories/`, `src/dto/`.
- **Domain-screaming**: `src/modules/deviations/`, `src/modules/action-plans/`, `src/modules/appeals/`, `src/modules/emergency-closures/`.

### Pitfalls
- Splitting top-level modules by domain while still coupling internal `service/` and `db/` folders directly to ORM/framework types.

---

## Chapter 22: The Clean Architecture

### Principle
Unifies Hexagonal (Ports & Adapters), DCI, and BCE around **The Dependency Rule**: *source code dependencies may only point inward*. Inner circles must never reference any name (class, function, variable) or data format declared in outer circles.

| Ring (Outer -> Inner) | Contents | Changes When |
|---|---|---|
| **Frameworks & Drivers** | DB, web framework, devices, external systems (glue code) | Technology changes |
| **Interface Adapters** | Controllers, Presenters, Gateways, Views (all MVC, all SQL) | External <-> internal format changes |
| **Use Cases** | Application-specific rules orchestrating Entities | Application behavior changes |
| **Entities** | Enterprise-wide critical business rules | Domain truth changes (least often) |

### Why
Produces systems independent of frameworks, UI, databases, and external agencies, while making core business rules fast and isolated to unit test.

### How to apply
- Cross boundaries without violating the Dependency Rule via DIP: `Controller -> [[Input Boundary]] <-.- Use Case Interactor -> [[Output Boundary]] <-.- Presenter -> View`, and `Use Case Interactor -> [[Data Access Interface]] <-.- Data Access -> Database`.
- Pass only simple, isolated data structures (`POJO`, DTO, struct, map, arguments) shaped for the inner ring—never Entities or ORM rows. (In simple REST APIs, teams may return `Output` directly from the Use Case and let the Controller format responses, provided the Use Case still imports nothing from HTTP/DI/ORM.)
- Wire all concrete adapters and DI bindings in the outer module (`Main`).

### Example
Complete 4-ring walkthrough for `RejectActionPlan` (`ts`):
```text
src/modules/action-plans/
├── domain/                 # Ring 1 (Entities): pure TypeScript
│   ├── action-plan.ts
│   └── errors.ts           # InvalidTransition, ReasonRequired
├── application/            # Ring 2 (Use Cases): orchestrates entity & defines ports
│   ├── reject-action-plan.ts
│   ├── reject-action-plan.dto.ts
│   └── ports.ts            # ActionPlanRepository, EventPublisher, Clock
├── adapters/               # Ring 3 (Interface Adapters): translates outside <-> inside
│   ├── http/{action-plans.controller.ts, reject-action-plan.request.ts, action-plan.presenter.ts}
│   ├── persistence/{prisma-action-plan.repository.ts, action-plan.mapper.ts}
│   └── messaging/kafka-event-publisher.ts
└── action-plans.module.ts  # Ring 4 ("Main"): binds ports to adapters + DomainErrorFilter
```

```ts
// domain/action-plan.ts (no NestJS, Prisma, or class-validator imports)
export class ActionPlan {
  private constructor(readonly id: bigint, private _status: ActionPlanStatus, private _rejectionReason: string | null, readonly version: number) {}
  static restore(p: { id: bigint; status: ActionPlanStatus; rejectionReason: string | null; version: number }) {
    return new ActionPlan(p.id, p.status, p.rejectionReason, p.version);
  }
  reject(reason: string) {
    if (this._status !== 'SUBMITTED') throw new InvalidTransition(this._status, 'REJECTED');
    if (!reason.trim()) throw new ReasonRequired();
    this._status = 'REJECTED';
    this._rejectionReason = reason.trim();
  }
  get status() { return this._status; }
  get rejectionReason() { return this._rejectionReason; }
}

// application/ports.ts & application/reject-action-plan.ts
export interface ActionPlanRepository { findById(id: bigint): Promise<ActionPlan | null>; save(p: ActionPlan): Promise<void>; }
export class RejectActionPlan {
  constructor(private plans: ActionPlanRepository, private events: EventPublisher, private clock: Clock) {}
  async execute(input: RejectInput): Promise<RejectOutput> {
    const plan = await this.plans.findById(input.actionPlanId);
    if (!plan) throw new ActionPlanNotFound(input.actionPlanId);
    plan.reject(input.reason);
    await this.plans.save(plan);
    const rejectedAt = this.clock.now();
    await this.events.publish({ type: 'ACTION_PLAN_REJECTED', payload: { id: plan.id.toString(), by: input.actorId, at: rejectedAt } });
    return { id: plan.id.toString(), status: 'REJECTED', reason: plan.rejectionReason!, rejectedAt };
  }
}

// adapters/persistence/prisma-action-plan.repository.ts (optimistic locking stays in adapter)
@Injectable()
export class PrismaActionPlanRepository implements ActionPlanRepository {
  constructor(private prisma: PrismaService) {}
  async findById(id: bigint) {
    const row = await this.prisma.actionPlan.findUnique({ where: { id } });
    return row ? ActionPlanMapper.toDomain(row) : null;
  }
  async save(p: ActionPlan) {
    const res = await this.prisma.actionPlan.updateMany({
      where: { id: p.id, version: p.version },
      data: { status: p.status, rejectionReason: p.rejectionReason, version: { increment: 1 } },
    });
    if (res.count === 0) throw new ConcurrentModification(p.id);
  }
}

// Testing across rings: Entity (pure, ms) | Use Case (in-memory fakes) | Persistence (real Postgres) | Controller (Supertest + mock use case)
it('rejects a submitted plan and publishes an event', async () => {
  const repo = new InMemoryActionPlanRepository([ActionPlan.restore({ id: 42n, status: 'SUBMITTED', rejectionReason: null, version: 1 })]);
  const events = new RecordingPublisher();
  const out = await new RejectActionPlan(repo, events, fixedClock('2026-11-09')).execute({ actionPlanId: 42n, reason: 'Missing photo', actorId: 'u1' });
  expect(out.status).toBe('REJECTED');
  expect(events.types).toEqual(['ACTION_PLAN_REJECTED']);
});
```

### Pitfalls
- Passing framework-generated ORM objects into `domain/` or `application/`.
- Applying full 4-ring ceremony (~9 files vs. ~3) to simple read-only list endpoints instead of reserving it for rule-rich flows.
