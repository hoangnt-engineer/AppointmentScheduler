# SOLID Design Principles (Chapters 7–11)

SOLID governs how to group functions and data structures into cohesive modules/classes so mid-level software tolerates change, stays understandable, and supports reuse:

| Principle | One-Line Summary | Component / Architecture Equivalent |
|---|---|---|
| **SRP** | One module is responsible to one actor | CCP; axes of change define boundaries |
| **OCP** | Open for extension, closed for modification | Protected component hierarchy |
| **LSP** | Subtypes must be substitutable for base types | Every implementation (including REST) honors the contract |
| **ISP** | Do not depend on what you do not use | CRP |
| **DIP** | Depend on stable abstractions, not volatile concretions | SDP + SAP, and the Dependency Rule |

---

## Chapter 7: SRP — Single Responsibility Principle

### Principle
A module should be responsible to **one, and only one, actor** (a group of users or stakeholders who want the system to change for the same reason).

### Why
Putting code for different actors in the same file/class causes:
1. **Accidental duplication**: `Employee` serves CFO (`calculatePay()`), COO (`reportHours()`), and DBA (`save()`). Sharing a `regularHours()` helper looks DRY, but changing it for CFO silently corrupts COO reports.
2. **Merge conflicts**: Separate teams (e.g., DBA changing schema and HR changing report format) edit the same source file simultaneously.

### How to apply
- Ask during code review: *"Who will request changes to this module?"*—not *"How many things does it do?"* (doing one thing applies to functions).
- Separate raw data (`EmployeeData` with no methods) from actor-specific classes (`PayCalculator`, `HourReporter`, `EmployeeSaver`), optionally hiding instantiation behind an `EmployeeFacade` (or keeping the primary method in `Employee` delegating to the others).
- Place truly shared domain rules in an **Entity**; keep actor-specific variations in separate **Use Cases**.
- Test for real vs. accidental duplication: *"If one side changes this rule, must the other change too?"* If no, keep separate.

### Example
Bad -> Good -> Best (`ts`):
```ts
// Bad: one class serves 3 actors (admin web, mobile push, DBA/persistence)
@Injectable()
export class DeviationService {
  constructor(private prisma: PrismaService) {}
  private isOverdue(d: Deviation) { return d.dueDate < new Date() && d.status !== 'CLOSED'; }
  async adminDashboard() { /* uses isOverdue(d) */ }       // actor: admin web
  async mobilePushPayload() { /* uses isOverdue(d) */ }    // actor: mobile (adds 24h grace later -> breaks admin!)
  async save(d: Deviation) { await this.prisma.deviation.update(/* ... */); } // actor: DBA
}

// Good: split by actor (coincidental duplication kept separate)
export class AdminDeviationDashboard { overdue(d: DeviationData) { return d.dueDate < now() && d.status !== 'CLOSED'; } }
export class MobileDeviationNotifier { overdue(d: DeviationData) { return addHours(d.dueDate, 24) < now() && d.status !== 'CLOSED'; } }
export class DeviationRepository { save(d: DeviationData) { /* Prisma */ } }

// Best: shared domain rule in Entity, channel-specific rule in Use Case
export class Deviation {
  isPastDue(at: Date) { return this.dueDate < at && this.status !== 'CLOSED'; }
}
export class GetAdminDashboard { /* calls deviation.isPastDue(now) */ }
export class BuildMobilePush { /* calls deviation.isPastDue(subHours(now, 24)) */ }
```

### Pitfalls
- Confusing SRP with "a class must only have one method" (each actor class legitimately holds a cohesive family of private helper methods).
- Blindly merging coincidental helpers across actors in the name of DRY.

---

## Chapter 8: OCP — Open-Closed Principle

### Principle
Software artifacts should be **open for extension, closed for modification** (Bertrand Meyer, 1988).

### Why
Adding a new feature (e.g., print pagination alongside a web financial report) should require adding new code with ideally zero edits to existing core behavior. OCP is most critical at the component level.

### How to apply
1. Split responsibilities by **SRP** (e.g., financial calculation vs. report presentation).
2. Invert dependencies via **DIP**: **to protect component A from changes in component B, make B depend on A**.
3. Place the highest-level `Interactor` (business rules) at the top with zero outward dependencies (`Views -> Presenters -> Controller -> Interactor <- Database`).
4. Hide internal details across boundaries (e.g., `FinancialDataGateway` between `FinancialReportGenerator` and `FinancialDataMapper`; `FinancialReportRequester` so `Controller` does not transitively depend on `FinancialEntities`).

### Example
Bad -> Good -> Best (`ts`):
```ts
// Bad: switch modified whenever a new channel is added
async notify(plan: ActionPlan, channel: 'EMAIL' | 'PUSH') {
  switch (channel) {
    case 'EMAIL': await this.ses.send(/* ... */); break;
    case 'PUSH': await this.sns.publish(/* ... */); break;
  }
}

// Good / Best: Notifier port in inner ring; adapters in outer ring; wired in Main
// application/ports.ts (no AWS imports)
export interface Notifier { supports(c: Channel): boolean; send(msg: PlanMessage): Promise<void>; }
export class NotifyPlanOwner {
  constructor(private notifiers: Notifier[]) {}
  async execute(msg: PlanMessage) {
    await Promise.all(this.notifiers.filter(n => n.supports(msg.channel)).map(n => n.send(msg)));
  }
}
// infrastructure/: SesNotifier, SnsNotifier, SmsNotifier implements Notifier
// action-plans.module.ts (Main): { provide: NOTIFIERS, useFactory: (e, p, s) => [e, p, s], inject: [SesNotifier, SnsNotifier, SmsNotifier] }
```

### Pitfalls
- Leaving `Controller` transitively coupled to `Entities` without a requester boundary interface.
- Hardcoding `switch`/`if-else` branching inside use cases for extensible output channels or formats.

---

## Chapter 9: LSP — Liskov Substitution Principle

### Principle
If for each object `o1` of type `S` there is an object `o2` of type `T` such that all programs written in terms of `T` behave unchanged when `o1` is substituted for `o2`, then `S` is a subtype of `T` (Liskov, 1988).

### Why
LSP applies to any contract/interface, including REST services. A single non-substitutable implementation breaks callers and forces significant architectural complexity (`if` branches, type checks, security/bug exposure).

### How to apply
- Design interfaces around actual guaranteed capabilities rather than forcing unimplemented operations.
- Externalize provider/vendor differences into configuration lookup tables rather than hardcoded conditionals.
- Enforce LSP with **shared contract tests** that every real adapter and test fake must pass.

### Example
Classic violation and architectural REST violation (`java`):
```java
// Violation: Square cannot change width and height independently like Rectangle
Rectangle r = getShape(); // actually Square
r.setW(5); r.setH(2);
assert r.area() == 10; // fails: Square returns 4

// Architectural violation: Acme REST endpoint expects "dest" instead of "destination"
if (driver.getDispatchUri().startsWith("acme.com")) { /* hardcoded vendor branch - rejected */ }
// Fix: config table mapping URI -> dispatch template ("acme.com" -> ".../dest/%s", "*.*" -> ".../destination/%s")
```

Contract separation and contract tests (`ts`):
```ts
// Bad: LocalStorage throws 'not supported' on getUrl(), forcing callers to check instanceof
// Good: split capabilities
interface FileStorage { save(key: string, data: Buffer): Promise<void>; }
interface UrlSigner { signedUrl(key: string, ttlSec: number): Promise<string>; }
class S3Storage implements FileStorage, UrlSigner { /* ... */ }
class LocalStorage implements FileStorage { /* ... */ }

// Best: shared contract test enforces identical semantics across real and fake implementations
export function fileStorageContract(make: () => FileStorage) {
  it('saves and overwrites idempotently', async () => {
    const s = make(); await s.save('k', buf1); await s.save('k', buf2); /* ... */
  });
}
```

### Pitfalls
- Throwing `UnsupportedOperationError` in subtypes.
- Scattering `instanceof` or `if (vendor === 'acme')` / `if (visitType === 'X')` checks across callers instead of using configuration or separate capability interfaces.

---

## Chapter 10: ISP — Interface Segregation Principle

### Principle
Clients should not be forced to depend on methods or component features they do not use.

### Why
In statically typed languages (e.g., Java), changing an unused method on a shared interface (`OPS`) forces unaffected clients (`User1`) to recompile and redeploy. At the architectural level, if system `S` depends on framework `F` which bundles unused features of database `D`, changes or bugs in those unused features of `D` can break or force redeployment of `F` and `S`.

### How to apply
- Split bloated interfaces into role/use-case-focused interfaces containing only the methods each consumer needs.
- Separate read operations (dedicated query classes returning read DTOs directly) from write operations (focused repository ports + domain entities).

### Example
Bad -> Good -> Best (`ts`):
```ts
// Bad: fat 25-method repository forces ApproveActionPlan and its test fakes to carry export/stats methods
interface ActionPlanRepository {
  findById(); findForStore(); findOverdue(); statisticsByRegion(); save(); approve(); reject(); exportCsv();
}

// Good: narrow ports tailored per use case
interface LoadActionPlan { findById(id: bigint): Promise<ActionPlan | null>; }
interface SaveActionPlan { save(p: ActionPlan): Promise<void>; }
class ApproveActionPlan { constructor(private load: LoadActionPlan, private save: SaveActionPlan) {} }
// Best: keep writes on narrow entity ports; move reads/exports to lightweight CQRS query classes returning DTOs
```

### Pitfalls
- Injecting a 40-method service into a single-purpose controller.
- Coupling read-heavy reporting/listing endpoints to write-side domain repositories.

---

## Chapter 11: DIP — Dependency Inversion Principle

### Principle
The most flexible systems depend only on **stable abstractions**, not on **volatile concretions**.

### Why
Interfaces are less volatile than implementations—well-designed changes extend implementations without altering the interface. Depending directly on volatile concretions (ORM, cloud SDKs, message brokers) drags volatile change and heavy integration dependencies into core business rules.

### How to apply
Follow the four coding rules for volatile concretions (stable standard-library classes like `java.lang.String` are fine):
1. Do not refer to volatile concrete classes; refer to abstract interfaces (often via an Abstract Factory).
2. Do not derive from volatile concrete classes (inheritance is the hardest source dependency).
3. Do not override concrete functions (overriding inherits the base dependency; make methods abstract).
4. Never mention the name of anything concrete and volatile in inner layers.

Accept that concrete wiring components (commonly `Main`, or DI module configuration) legitimately violate DIP to create concrete factories/implementations.

### Example
Bad -> Good -> Best (`ts`):
```ts
// Bad: use case imports Prisma and AWS SNS SDK directly
export class CloseStore {
  async execute(id: bigint) {
    await prisma.store.update({ where: { id }, data: { closed: true } });
    await new SNSClient({}).send(new PublishCommand({ TopicArn: process.env.TOPIC, Message: JSON.stringify({ id }) }));
  }
}

// Best: pure use case knows neither SDK nor DI framework; Main/Module wires implementations
export interface StoreRepository { markClosed(id: bigint): Promise<void>; }
export interface EventPublisher { publish(e: DomainEvent): Promise<void>; }
export class CloseStore {
  constructor(private stores: StoreRepository, private events: EventPublisher) {}
  async execute(id: bigint) { await this.stores.markClosed(id); await this.events.publish(new StoreClosed(id)); }
}
// Module (Main): { provide: CloseStore, useFactory: (r, e) => new CloseStore(r, e), inject: [STORE_REPO, EVENTS] }
```

### Pitfalls
- Treating DIP as forbidding `String` or stable standard-library types.
- Putting `@Inject` / framework annotations inside use cases when factory wiring in `Main` keeps them framework-free.
- Splitting DB commit and event publish across two non-transactional calls without handling failure in the outer adapter (use the outbox pattern inside the infrastructure adapter; keep the use case unaware).
