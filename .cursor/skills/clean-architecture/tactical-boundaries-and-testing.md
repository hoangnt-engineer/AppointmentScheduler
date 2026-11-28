# Tactical Boundaries, Services, Testing, and Embedded Architecture (Chapters 23–29)

## Chapter 23: Presenters and Humble Object

### Principle
At architectural boundaries, split behavior into a **Humble Object** (hard-to-test shell shrunk to zero logic) and a **testable component** holding every decision.

### Why
Views, SQL database drivers, and external service listeners are slow and brittle to test. Moving formatting and conditional logic into testable Presenters and Interactors keeps test suites fast and deterministic.

### How to apply
| Boundary | Humble Object (Minimal, Untested Shell) | Testable Logic Component |
|---|---|---|
| **UI** | `View`: blindly renders fields | `Presenter`: formats everything into a `ViewModel` |
| **Database** | `Gateway` impl: executes SQL | `Interactor`: tested with fake gateway |
| **ORM** | Data mapper (in DB layer) | — |
| **External Service** | Service listener: serializes/parses payloads | Application logic using plain structures |

- Make `ViewModel` contain only strings, booleans, or enums (pre-formatted dates/money, negative flags, button enable flags/labels).
- Remember: **"There is no such thing as an ORM"**—objects expose behavior, whereas ORMs load relational rows into data structures; ORMs are data mappers living in the database layer.

### Example
Presenter `ViewModel` (`ts`):
```ts
export interface DeviationViewModel {
  dueDateText: string;       // pre-formatted, e.g. "15/11/2026"
  penaltyText: string;       // e.g. "-1.200.000 ₫"
  penaltyIsNegative: boolean;// View only toggles red styling
  canAppeal: boolean;        // View only enables/disables button
  appealButtonLabel: string;
}
```

### Pitfalls
- Putting date formatting, permission checks, or visibility rules inside UI views/templates.
- Treating ORM models (e.g., Prisma/JPA models) as domain entities.

---

## Chapter 24: Partial Boundaries

### Principle
When full two-way boundaries (bidirectional polymorphic interfaces, input/output structs, independent build/deploy units) cost too much upfront, build a **Partial Boundary**—trading strict isolation for lower immediate cost.

### Why
Allows reserving space for future separation without paying full deployment-splitting costs before they are needed.

### How to apply
Three options, ordered by structural strength:
1. **Skip the last step**: Implement full interfaces and DTOs, but compile and deploy as one component (risk: erodes over time if not enforced, as happened with FitNesse's web server).
2. **One-dimensional boundary (Strategy)**: Client uses `ServiceBoundary` implemented by `ServiceImpl` (risk: lacks an inverse interface, so shortcuts from `ServiceImpl` back to `Client` must be prevented by discipline/linting).
3. **Facade**: Client calls one `Facade` class delegating to `Service1..N` (risk: no dependency inversion—client transitively depends on every service and recompiles when any changes).

### Example
- **Strategy**: `Client -> [[ServiceBoundary]] <-.- ServiceImpl` (guard against shortcut `ServiceImpl -.-> Client`).
- **Facade**: `Client -> Facade -> Service1, Service2, Service3`.

### Pitfalls
- Letting partial boundaries decay silently when nobody monitors reverse imports or shortcut calls.

---

## Chapter 25: Layers and Boundaries

### Principle
Systems contain more boundaries than just UI, Business Rules, and DB: boundaries exist along every **independent axis of change**. **The higher-level caller always owns and defines the API.**

### Why
Sub-concerns like language localization, transport delivery, storage, and networking evolve independently. Defining the API in the higher-level caller keeps lower-level implementations dependent inward.

### How to apply
- Inspect Hunt the Wumpus axes: `TextDelivery` (shell, SMS, chat) depends on `Language` (English, Spanish), which depends on `GameRules`, which is also depended on by `DataStorage` and `Network`.
- Further split high-level streams (e.g., `MoveManagement` vs. `PlayerManagement`) into service boundaries only when required (e.g., client/server multiplayer).
- For every potential boundary, choose **full boundary**, **partial boundary**, or **skip**—act at the first sign of friction, when implementing the boundary is still cheaper than ignoring it.

### Example
`TextDelivery -> Language -> GameRules <- DataStorage` and `Network -> GameRules`. `GameRules` owns the storage and language APIs; `Language` owns the delivery API.

### Pitfalls
- Applying YAGNI blindly until missing boundaries become prohibitively expensive to retrofit, or creating full boundaries before any independent axis exists.

---

## Chapter 26: The Main Component

### Principle
**`Main`** is the dirtiest, lowest-level component and entry point: it constructs concrete Factories, Strategies, and configurations, wires DI, and hands control to the high-level application. Nothing depends on `Main` except the OS.

### Why
Isolating all concrete dependencies and DI framework wiring inside `Main` allows every inner component to remain pure and DIP-compliant.

### How to apply
- Confine concrete repository/publisher instantiations and DI `@Module` / container bindings to `Main` (`main.ts` and module wiring files).
- Treat `Main` as an outer plugin: maintain distinct `Main` configurations per environment (Dev, Test, Prod), region, or customer.

### Example
Environment-specific `Main` wiring (`ts`):
```ts
@Module({})
export class InfrastructureModule {
  static forEnv(env: string): DynamicModule {
    const publisher = env === 'local' ? ConsoleEventPublisher : KafkaEventPublisher;
    return { module: InfrastructureModule, providers: [{ provide: EVENTS, useClass: publisher }], exports: [EVENTS] };
  }
}
// app.module.ts: imports: [InfrastructureModule.forEnv(process.env.NODE_ENV)]
```

### Pitfalls
- Placing `if (env === ...)` checks, `process.env`, or `new ConcreteClient()` inside use cases or domain entities.

---

## Chapter 27: Services: Great and Small

### Principle
**"Service" or "microservice" is NOT an architecture.** True architectural boundaries cut **through** services, dividing each service internally into components governed by the Dependency Rule.

### Why
Service-oriented architectures fail under two common fallacies:
1. **Decoupling fallacy**: Separate processes still couple through shared data records/schemas—changing one field breaks all services using it.
2. **Independent develop/deploy fallacy**: Because services remain data-coupled and vulnerable to cross-cutting features, teams still coordinate releases.

### How to apply
Design internal service components with SOLID: place shared workflows in abstract base components (`Finder`, `Selector`, `Dispatcher`) and isolate feature variants (`Rides`, `Kittens`) as pluggable components via Strategy/Template Method instantiated by a UI-controlled factory.

### Example
**The Kitty Problem**: A functional microservice chain (`TaxiUI -> TaxiFinder -> TaxiSelector -> TaxiDispatcher`, `TaxiFinder -> TaxiSuppliers`) forces edits to **every service** when adding kitten delivery rules (allergic drivers, 3-day car cooldown). With SOLID components inside the architecture, adding `Kittens` deploys as a new plugin component and only updates `TaxiUI`/factory.

### Pitfalls
- Turning monoliths into "expensive remote function calls" (`number of microservices ≈ number of developers`) without enforcing internal component boundaries.

---

## Chapter 28: The Test Boundary

### Principle
**Tests are part of the architecture**, residing in the **outermost circle**—concrete, detailed, and pointing inward, with zero production dependencies on tests.

### Why
- **Fragile Tests Problem**: Tests driven through volatile GUIs break en masse on minor UI changes, causing developers to reject simple feature changes.
- **1-to-1 Structural Coupling**: Mirroring every production class with a dedicated test class freezes production refactoring as code grows more abstract and tests grow more specific.

### How to apply
- Build a **Testing API** (a superset of interactors/adapters) that bypasses auth/security, skips slow resources, sets preconditions directly, and lets business-rule tests decouple from internal class layouts.
- Deploy the Testing API in a separate component if its bypass capabilities pose a production risk.

### Example
Test-only `TestingApi` (`ts`):
```ts
// test/support/testing-api.ts: built only in test environments
export class TestingApi {
  constructor(private app: INestApplication) {}
  givenSubmittedPlan(overrides = {}) { /* direct setup bypassing creation rules */ }
  asUser(role: Role) { /* fake token bypassing real auth */ }
  reject(id: bigint, reason: string) {
    return this.app.get(RejectActionPlan).execute({ actionPlanId: id, reason, actorId: 'test' });
  }
}
```

### Pitfalls
- Testing core business rules through GUI navigation, or coupling test suites 1-to-1 to internal query/helper classes (e.g., Jest specs bound to individual query classes instead of use-case boundaries).

---

## Chapter 29: Clean Embedded Architecture (James Grenning)

### Principle
Software does not degrade physically, but unchecked hardware/platform coupling turns clean software into rigid **firmware**. Insert thin abstraction seams—**HAL**, **PAL**, **OSAL**—so application logic remains portable and testable off hardware.

### Why
Stopping at "make it work" (the "app-titude test" instead of Kent Beck's *make it work, make it right, make it fast*) creates a target-hardware bottleneck where code can only run on slow, buggy physical boards. Backend systems suffer the exact same "firmware" rot when calling AWS SDK, Kafka, or Prisma directly inside business logic.

### How to apply
| Layer | Hides | Example |
|---|---|---|
| **HAL** (Hardware Abstraction Layer) | Hardware behind software-intent APIs | `Indicate_LowBattery()` instead of `Led_TurnOn(5)` |
| **PAL** (Processor Abstraction Layer) | Chip registers & compiler extensions | `stdint.h` instead of vendor `acmetypes.h` |
| **OSAL** (OS Abstraction Layer) | RTOS primitives | Swap RTOS by replacing only OSAL |

Bind concrete hardware implementations at link-time or runtime rather than scattering `#ifdef` directives.

### Example
- **Anti-example**: Telecom app repeating `#ifdef BOARD_V2` thousands of times (violates DRY).
- **Backend equivalent**: Wrapping AWS/Kafka/Prisma behind thin inner interfaces (`EventPublisher`, `FileStorage`) acts as a backend HAL so tests run without LocalStack or a live database.

### Pitfalls
- Scattering platform `#ifdef` switches or SDK imports throughout business logic, turning the whole codebase into untestable "firmware."
