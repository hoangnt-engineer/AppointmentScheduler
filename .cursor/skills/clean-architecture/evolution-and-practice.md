# Architecture Evolution, Trade-Offs, and Practical Execution (SA-1 to SA-5 & Practice)

## SA-1: When Clean Architecture Is Overkill vs. Worth It

### Principle
Clean Architecture is **insurance against change cost**. Apply full 4-ring separation selectively to rule-heavy, volatile modules; use lightweight **partial boundaries** (e.g., query classes returning DTOs directly) for simple CRUD/read endpoints.

### Why
Uniformly applying 4 rings everywhere adds file overhead without value on trivial endpoints, whereas skipping boundaries on state-machine domains breeds regression bugs and coupling.

### How to apply
| Signal | Overkill (Partial / Simple) | Worth Full Clean Architecture |
|---|---|---|
| **Business rules** | Simple CRUD, few conditions | State machines, RBAC, complex calculations (deadlines, scores, penalties) |
| **Lifespan** | Prototype, script, POC | Multi-year system with many releases |
| **Teams** | 1 small team | Multiple teams editing one codebase |
| **Entry channels** | REST only | REST + Kafka + SQS + cron invoking the same rules |
| **Infrastructure** | Guaranteed fixed | Potential DB, broker, or cloud changes |
| **Test needs** | Manual / minimal sufficient | Fast isolated testing of thousands of rule scenarios |

Use the **interface deletion test**: *"If I remove this interface, do I lose fake testability or isolation from a volatile SDK/ORM?"* If no, remove it.

### Example
In one service, apply full 4 rings (`domain/`, `application/`, `adapters/`, `module`) to `action-plans`, `emergency-closures`, and `appeals`, while using direct DTO query classes for read-only listing/reporting endpoints.

### Pitfalls (Over-Engineering Signs)
- Single-implementation interfaces never faked in tests.
- Three layers of 1-to-1 mappers that transform nothing.
- Pass-through use cases containing zero rules.
- New developers needing a full day to locate where to add one field.

---

## SA-2: Comparing Architectural Styles

### Principle
Architectural styles share the inward-dependency goal and combine naturally into pragmatic hybrids.

### Why
Understanding strengths and gaps prevents cargo-culting one pure template where a hybrid fits better.

### How to apply
| Style | Core Idea | Dependency Direction | Strengths | Weaknesses | Best Fit |
|---|---|---|---|---|---|
| **Traditional Layered** | `Controller -> Service -> Repository -> DB` | Top-down (business depends on DB) | Simple, familiar | DB/framework coupling; relaxed layers | Simple CRUD, small teams |
| **Hexagonal (Ports & Adapters)** | Core owns ports; outer adapters implement | Inward to core | Easy adapter swap & core tests | Prescribes little inside core | Multiple I/O channels |
| **Onion** | Domain model at center, domain & app services around | Inward to center | Strong domain focus | Almost identical to Clean, different names | Rich domains |
| **Clean Architecture** | Entities, Use Cases, Adapters, Frameworks + Dependency Rule | Strictly inward | Explicit rules; unifies Hexagonal/Onion | More files; easy to over-apply | Long-lived, rule-rich apps |
| **DDD Layered** | Presentation, App, Domain, Infra + bounded contexts/aggregates | Infra -> Domain (with DIP) | Ubiquitous language, business boundaries | High modeling investment | Complex multi-domain apps |
| **Vertical Slice** | One slice per feature from HTTP to DB | Flexible per slice | Fast delivery, low cross-talk | Shared rules easily duplicate/scatter | Independent features |
| **Modular Monolith** | One deployable with hard-enforced module boundaries | Via public module APIs only | Monolith cost; microservice-ready | Requires tooling to enforce boundaries | Most mid-sized enterprise apps |

### Example
Common hybrid: **Modular Monolith** split by DDD bounded contexts, using **Clean/Hexagonal** inside rule-heavy modules and **Vertical Slice** query handlers for read endpoints.

### Pitfalls
- Creating a "monolith with folders" where modules freely import each other's internals without tooling enforcement.

---

## SA-3: Microservices vs. Monolith via Boundaries

### Principle
The real question is **"where are the boundaries and how strong must they be?"**—not "monolith vs. microservice." Microservices are simply the strongest, costliest boundary.

### Why
Network boundaries add latency, failure modes, retries, idempotency, distributed tracing, and deployment overhead.

### How to apply
| Boundary Level | Call Cost | Operational Cost | Extract When |
|---|---|---|---|
| **Monolith module** | Function call (ns) | Low | Default |
| **Separate package** | Function call | Low (needs versioning) | Other repos/teams reuse it |
| **Separate service** | Network (ms, can fail) | High (deploy, monitor, retry, idempotency, contracts) | Independent scaling, release cadence, fault isolation, or exclusive team ownership |

Safe 4-step extraction process:
1. Enforce a public module API inside the monolith via lint/dependency rules.
2. Isolate data ownership (each module reads/writes only its own tables; cross-module data goes via API or events, never cross-joins).
3. Replace synchronous calls with async events where immediate responses are unnecessary (reduces temporal coupling).
4. Extract to a service by swapping only outer adapters; the core remains untouched.

### Example
Convert in-process module interface calls into an HTTP/Kafka adapter pair once independent scaling or team release cadence justifies it.

### Pitfalls
- **Distributed monolith**: Multiple services sharing a database, deploying in lockstep, chained synchronously, and breaking together on cross-cutting changes (like Chapter 27's Kitty problem).

---

## SA-4: Deployment and Team Structure (Conway's Law)

### Principle
Systems copy organizational communication structures (**Conway's Law**). Apply **Inverse Conway**: align teams with desired architectural boundaries so each bounded context has one clear owner.

### Why
Three teams editing one shared component daily reproduce the "morning-after syndrome" (Chapter 14). The real test of boundaries is **single-action deployment** without coordinating release schedules across teams.

### How to apply
Map Team Topologies to Clean Architecture:
- **Stream-aligned**: Owns entities and use cases for one business module.
- **Platform**: Supplies shared infrastructure adapters (`Kafka`, `S3`, `auth`) as versioned REP packages.
- **Enabling**: Maintains fitness functions, linters, and module templates.
- **Complicated-subsystem**: Owns a stable, abstract SAP component depended upon by many modules.

### Example
Instead of splitting teams into frontend/backend/DB silos that force cross-team handoffs per feature, assign each bounded context (`action-plans`, `appeals`) to a stream-aligned team.

### Pitfalls
- Letting release schedules dictate component splits, producing one arbitrary component per team regardless of domain boundaries.

---

## SA-5: Evolutionary Architecture — ADRs and Fitness Functions

### Principle
Prevent gradual architectural erosion with **Architecture Decision Records (ADRs)** documenting *why* decisions were made and automated **fitness functions** enforcing boundaries in CI.

### Why
Architecture rots through tiny daily shortcuts rather than malicious intent; compilers and CI checks block shortcuts before merge.

### How to apply
1. Record major choices (including deliberate partial boundaries or stdlib/read-only Dependency Rule exceptions) in short ADRs (Context, Decision, Alternatives, Positive/Negative Consequences, Status/Date).
2. Enforce the Dependency Rule, cross-module encapsulation, and cycle checks automatically in CI (`dependency-cruiser`, ESLint, ArchUnit, `madge`), plus track domain test speed (no network) and Kafka schema contract tests.

### Example
ADR format (`ADR-007`): Context (*state rules duplicated across 4 services and 2 queries causing 3 bugs*) -> Decision (*move transitions into `ActionPlan` entity; migrate `action-plans` first*) -> Consequences (*+ DB-free unit tests, - ~6 new mapper files, needs lint blocking direct `prisma.actionPlan.update`*).

Automated fitness functions (`js`, `json`, `java`):
```js
// .dependency-cruiser.js (run in CI: npx depcruise src --config .dependency-cruiser.js)
module.exports = {
  forbidden: [
    { name: 'domain-is-pure', severity: 'error',
      from: { path: '^src/modules/[^/]+/domain' },
      to: { path: '(^src/modules/[^/]+/(application|adapters))|node_modules/(@nestjs|@prisma|kafkajs|@aws-sdk)' } },
    { name: 'application-no-adapters', severity: 'error',
      from: { path: '^src/modules/[^/]+/application' },
      to: { path: '(^src/modules/[^/]+/adapters)|node_modules/(@nestjs|@prisma|kafkajs|@aws-sdk)' } },
    { name: 'no-cross-module-internals', severity: 'error',
      from: { path: '^src/modules/([^/]+)/' },
      to: { path: '^src/modules/([^/]+)/(domain|adapters)', pathNot: '^src/modules/$1/' } },
    { name: 'no-circular', severity: 'error', from: {}, to: { circular: true } },
  ],
};
```
```json
// ESLint (editor feedback on domain/**)
"no-restricted-imports": ["error", { "patterns": ["@nestjs/*", "@prisma/*", "kafkajs", "@aws-sdk/*", "**/adapters/**"] }]
```
```java
// Java ArchUnit
@ArchTest
static final ArchRule layers = onionArchitecture()
  .domainModels("..domain.model..")
  .domainServices("..domain.service..")
  .applicationServices("..application..")
  .adapter("persistence", "..adapters.persistence..")
  .adapter("rest", "..adapters.rest..");

@ArchTest
static final ArchRule noSpringInDomain = noClasses().that().resideInAPackage("..domain..")
  .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta.persistence..");
```

### Pitfalls
- Relying on human code review alone to stop boundary violations, or letting ADR rationales disappear in chat history.

---

## Practical Layered-Service Migration, Anti-Patterns, and Tactical Rules

### Principle
Refactor legacy layered services incrementally via the **strangler fig** pattern—never stop feature delivery and never attempt a big rewrite. Prioritize the highest-churn modules (`git log --format= --name-only | sort | uniq -c | sort -rn`).

### Why
High-churn modules carry the highest change cost and deliver the fastest return on clean boundaries.

### How to apply
**7-Step Strangler Migration Roadmap**:
0. **Measure**: Graph dependencies (`depcruise --output-type dot`), list cycles, count direct ORM/SDK imports in services.
1. **Stop new debt**: Add CI fitness rules blocking reverse imports (e.g., DB layer importing services or HTTP DTOs).
2. **Pure inputs & domain errors**: Map HTTP DTOs to plain input objects in controllers; throw domain errors from use cases/queries and translate them to HTTP status codes in one exception filter (eliminating `BadRequestException` inside DB layers).
3. **Introduce ports**: Place inner-ring interfaces in front of volatile query classes and SDKs (`EventPublisher`, `FileStorage`); wire in `Main` (`*.module.ts`).
4. **Move rules into entities**: Consolidate scattered state transitions into entity methods (`ActionPlan.approve()`, `EmergencyClosure.reopen()`) backed by regression and pure unit tests.
5. **Unify entry channels**: Treat Kafka/SQS consumers as controllers (parse/validate -> plain input -> shared use case -> retry/DLQ; idempotency lives in use case or DB unique constraints).
6. **Harden module boundaries**: Export only public use cases via module `index.ts`; ban cross-module deep imports.

**Tactical Implementation Rules**:
- **Transactions**: Use case expresses transactional need via a `UnitOfWork.run(fn)` port; outer adapter implements via DB `$transaction`.
- **3-Tier Validation**: Input format/length in Controller (`class-validator`), business rules in Entity/Use Case (consumers bypass HTTP controllers!), and uniqueness/FK integrity in the database.
- **Use-case unit tests**: Use hand-written in-memory fakes (`InMemory...Repository`, `RecordingPublisher`) verified by shared contract tests instead of fragile ORM mocks.
- **Cross-context sync vs. async & shared DB**: Use sync only when an immediate answer is required (e.g., authz); prefer async events otherwise (handling idempotency, ordering, eventual consistency). Never share writable schemas across services—if temporarily shared, enforce single-writer ownership and read via views/APIs.
- **Communicating architectural ROI**: Express value in feature lead time, regression bug count, onboarding time, incident hours, and Gorman's 40x curve, bundled incrementally into active feature work.

### Example
Common Anti-Patterns and Fixes:

| Anti-Pattern | Symptom | Violated Principle | Fix |
|---|---|---|---|
| **Anemic domain + fat service** | Entities hold fields only; 1,500-line service holds all rules | SRP, Entities | Move state transitions and invariants into entities |
| **ORM entity as domain model** | Prisma/JPA decorators inside business rules | Dependency Rule, Ch. 30 | Separate pure domain model + outer mapper |
| **HTTP DTO passed to DB** | DB query accepts `CreateXDto` and throws `BadRequestException` | Ch. 20, 22 | Controller maps to plain input; domain error + global filter |
| **Relaxed layering / DB -> service** | Controller injects repo; DB query injects service | Ch. 34, Dependency Rule | Export only use cases; enforce direction via linter |
| **Giant `common`/`utils`** | Every module imports `common`; tiny edit retests everything | CRP, Zone of Pain | Split by change reason; return helpers to owning modules |
| **Module cycles (`forwardRef()`)** | Circular import warnings; bloated unit test setups | ADP | Break with DIP interface, shared module, or events |
| **Framework marriage** | Domain classes extend framework base classes | Ch. 32 | Confine framework to outer adapters; wire in `Main` |
| **Fragile tests** | Renaming one internal function breaks 200 tests | Ch. 28 | Test through use-case boundary / Testing API |

### Pitfalls
- Requesting a 3-month "refactoring freeze" instead of embedding small MR-sized steps into feature delivery.
- Replacing a monolith with a distributed monolith or skipping ADRs when accepting pragmatic exceptions.
