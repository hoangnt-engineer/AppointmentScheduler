# Programming Paradigms (Chapters 3–6)

All three programming paradigms (discovered between 1958 and 1968) subtract capabilities rather than adding new ones. Each imposes discipline on a fundamental architectural concern:

| Paradigm | Origin | Removes | Discipline On | Architectural Role |
|---|---|---|---|---|
| Structured | Dijkstra, 1968 | `goto` | Direct transfer of control | Algorithmic foundation of modules |
| Object-Oriented | Dahl & Nygaard, 1966 | Unrestricted function pointers | Indirect transfer of control | Crossing architectural boundaries |
| Functional | Church 1936, Lisp 1958 | Assignment | Variable mutation | Data location and mutation control |

---

## Chapter 4: Structured Programming

### Principle
Impose discipline on direct control flow by eliminating unrestricted `goto` jumps; per Böhm and Jacopini, every algorithm can be expressed using sequence, selection (`if/then/else`), and iteration (`do/while`).

### Why
Unrestricted `goto` prevents decomposing code into small, provable units. While Euclidean formal proofs of whole programs never proved practical, Dijkstra observed that software relies on scientific falsification rather than mathematical proof: **testing can only show the presence of bugs, never their absence**. Software is accepted as correct when rigorous tests fail to prove it wrong.

### How to apply
Design modules, components, and services as small, isolated, composable units with clear inputs and outputs so automated tests can easily attempt to falsify them.

### Example
Decompose module control flow into nested sequence/selection/iteration blocks rather than arbitrary jumps, enabling deterministic unit tests on each small unit.

### Pitfalls
- Building sprawling, tightly coupled modules whose behavior cannot be meaningfully falsified by isolated unit tests.

---

## Chapter 5: Object-Oriented Programming

### Principle
Architecturally, OO is the ability to use **safe polymorphism** to gain absolute control over the direction of every source code dependency in the system (**Dependency Inversion**).

### Why
Evaluating OO's three classic traits:
- **Encapsulation (0/1)**: C already had strict encapsulation via opaque structs in headers (`struct Point;`, `makePoint()`, `distance()`). C++ weakened this by requiring private fields in headers; Java and C# removed header separation.
- **Inheritance (1/2)**: C already faked inheritance via layout-compatible struct casting (`NamedPoint` -> `Point*`); OO merely made it safer and more ergonomic.
- **Polymorphism (the real contribution)**: C had function pointers, which were error-prone and dangerous. OO made polymorphism safe, turning the late-1950s UNIX driver plugin model into an everyday architectural tool.

Inverting source dependencies via interfaces lets UI and database depend on business rules—never the reverse—giving **independent deployability** and therefore **independent developability**.

### How to apply
Insert an interface at architectural boundaries: at runtime, high-level policy invokes low-level code through the interface, while at compile/source time, the low-level implementation depends inward on the interface.

### Example
Historical UNIX device-independent I/O plugin model (`c`):
```c
struct FILE { void (*open)(char*, int); void (*close)(); int (*read)(); void (*write)(char); void (*seek)(long, int); };
void copy() { int c; while ((c = getchar()) != EOF) putchar(c); } // getchar() calls STDIN->read()
```

Source-dependency inversion in a use case (`ts`):
```ts
// Bad: use case imports concrete Prisma client directly (source dependency follows control flow)
// Good: use case defines/depends on interface; Prisma adapter implements it (arrow points inward)
export interface ActionPlanRepository {
  findById(id: bigint): Promise<ActionPlan | null>;
  save(p: ActionPlan): Promise<void>;
}

export class ApproveActionPlan {
  constructor(private readonly plans: ActionPlanRepository) {}
  async execute(id: bigint) {
    const p = await this.plans.findById(id);
    p?.approve();
    if (p) await this.plans.save(p);
  }
}
```

### Pitfalls
- Equating OO with class hierarchies or getters/setters while letting source dependencies follow runtime control flow directly into databases and frameworks.

---

## Chapter 6: Functional Programming

### Principle
Impose discipline on assignment: variables in pure functional programs do not mutate. All race conditions, deadlocks, and concurrent update errors exist solely because of mutable variables.

### Why
No mutable state means no race conditions; no mutable locks means no deadlocks. Because total immutability across infinite history would demand infinite memory and CPU, real systems use two pragmatic compromises.

### How to apply
1. **Segregate mutable state**: Partition components into pure immutable logic and a minimal mutable-state boundary protected by mechanisms like transactional memory (`atom` compare-and-swap, suited for simple single-variable updates—not coordinated multi-variable invariants). Push as much logic as possible into immutable functions.
2. **Event Sourcing**: Store only immutable transactions/events instead of updating state in place; derive current state by folding events (optionally taking periodic midnight snapshots and replaying only subsequent events). Applications reduce to Create and Read—eliminating Update/Delete concurrent write conflicts.

### Example
Mutable loop (`java`) vs. lazy immutable sequence (`clojure`):
```java
// Mutable variable i changes every iteration
for (int i = 0; i < 25; i++) System.out.println(i * i);
```
```clojure
;; No variable mutates; lazy infinite sequence yields only 25 elements
(println (take 25 (map (fn [x] (* x x)) (range))))
```
*(In distributed architectures, append-only history tables, outbound Kafka events, and audit logs apply the same principle—though redelivery still requires idempotency.)*

### Pitfalls
- Scattering mutable state through concurrent request/message handlers.
- Using compare-and-swap atoms across multiple interdependent variables where invariants span fields.
- Forgetting idempotency when consuming append-only/event-sourced messages that may be redelivered.
