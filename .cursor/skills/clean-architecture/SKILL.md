---
name: clean-architecture
description: Design, structure, and review software architecture using Robert C. Martin's Clean Architecture: programming paradigms, SOLID principles, component cohesion and coupling (REP, CCP, CRP, ADP, SDP, SAP), architectural boundaries, the Dependency Rule, entities, use cases, ports and adapters, humble objects, package organization, and database, web, or framework independence. Use when designing or reviewing application architecture, layering, dependency direction, module/package structure, or service boundaries, or when the user mentions Clean Architecture or Uncle Bob.
disable-model-invocation: true
---

# Clean Architecture

Keep the cost of change low throughout a system's lifetime by separating valuable **policy** (business rules) from replaceable **details** (database, web, frameworks, I/O) and forcing all source dependencies to point inward toward policy.

## How to use

- **Designing**: Start from domain capabilities and business rules (`Entities` -> `Use Cases`), define inner-ring ports for I/O, choose full vs. partial boundaries proportional to rule complexity, and defer database, web, and framework wiring to `Main`.
- **Reviewing**: Trace import/dependency arrows across layers and modules, check the checklist below, look up violations in the decision table, and report findings concisely (`location - violated principle - problem - fix`).
- Scope note: Focus on system/module/class structure, boundaries, and dependency direction; use `clean-code` for code-level naming, functions, and comments.

## Core Layer Model and the Dependency Rule

| Ring (Outer -> Inner) | Responsibility | Changes When |
|---|---|---|
| **Frameworks & Drivers** | DB engines, web frameworks, message brokers, `Main` DI wiring | Technology/tools change |
| **Interface Adapters** | Controllers, Presenters, Gateways, ViewModels, mappers, SQL | External <-> internal format changes |
| **Use Cases** | Application-specific rules orchestrating entities, input/output ports | Application workflows change |
| **Entities** | Enterprise-wide critical business rules and core domain state | Domain truth changes |

**The Dependency Rule**: Source code dependencies must point strictly **inward**. Inner circles must never mention any class, function, variable, annotation, or framework-generated data format declared in an outer circle.

- **Crossing boundaries**: When control flows outward (`Use Case -> Presenter`), invert the compile-time dependency using an interface (**Output Port**) declared in the inner ring and implemented in the outer ring.
- **Boundary data**: Pass only plain, isolated data structures (`DTO`, struct, map, arguments) shaped for the inner ring—never ORM rows or domain entities.

## Quick Decision Table

| Problem / Smell | Principle / Mechanism | Reference File |
|---|---|---|
| Effort per feature spikes; "clean later" or "big rewrite" pressure | Effort metric, Structure > Behavior, Q2 priority | [introduction-and-values.md](introduction-and-values.md) |
| Untestable control flow; mutable-state race conditions; OO coupling | Structured falsification, OO Dependency Inversion, FP/Event Sourcing | [programming-paradigms.md](programming-paradigms.md) |
| Multiple teams edit one class; `switch` on channels; fat repos; SDKs in rules | SRP, OCP, LSP (+ contract tests), ISP, DIP | [solid-principles.md](solid-principles.md) |
| Bloated `common` utils; circular imports (`forwardRef`); rigid unstable core | REP, CCP, CRP, ADP, SDP (`I`), SAP (`A`, `D`) | [component-principles.md](component-principles.md) |
| Premature DB/framework lock-in; ORM models in rules; framework-named folders | Policy vs. Details, Screaming Architecture, 4-ring Clean Architecture | [architecture-boundaries.md](architecture-boundaries.md) |
| Logic in UI views; fragile GUI/1-to-1 tests; "firmware" SDK calls; distributed monolith | Humble Object, Partial Boundaries, `Main`, Service internals, Testing API, HAL | [tactical-boundaries-and-testing.md](tactical-boundaries-and-testing.md) |
| Controllers bypass services to call repos; ORM/framework annotations in entities | DB/Web/Frameworks as Details, Package by Component | [details-database-web-frameworks.md](details-database-web-frameworks.md) |
| Over-engineered CRUD; decaying monolith boundaries; legacy migration | Selective CA, Architecture styles, Conway/Team Topologies, ADRs, Fitness functions | [evolution-and-practice.md](evolution-and-practice.md) |

## Architecture Review Checklist

1. **Screaming structure**: Do top-level directories reveal the domain rather than the framework?
2. **Dependency Rule**: Are `domain` and `application` free of framework, ORM, HTTP, and cloud SDK imports?
3. **Acyclic modules (ADP)**: Are component/module dependency graphs free of circular imports?
4. **Rule placement**: Are core domain invariants inside entities rather than duplicated across controllers, consumers, or queries?
5. **Boundary payloads**: Do use cases accept/return plain data structures rather than HTTP DTOs or ORM rows?
6. **Isolated testability**: Do business-rule unit tests run fast without a DB, broker, or HTTP server?
7. **Channel extensibility (OCP)**: Can a new entry channel (e.g., Kafka consumer) or output adapter be added without editing business rules?
8. **Infrastructure isolation (DIP)**: Is swapping a broker or storage provider confined to outer adapters and `Main`?
9. **No over-engineering**: Does every single-implementation interface enable fake testing or shield a volatile dependency?
10. **Encapsulation (CRP / Package by Component)**: Are cross-module imports restricted to public module APIs (blocking deep internal imports)?
11. **Substitutability (LSP)**: Are vendor/type variations configured via strategies/tables rather than scattered `if (type === ...)` branches?
12. **Resilient tests**: Are tests decoupled from UI flows and 1-to-1 internal class structure via use-case boundaries / Testing APIs?
13. **Clean wiring (`Main`)**: Are concrete instantiations, `process.env`, and DI bindings isolated to `Main` / module config?
14. **Evolution governance**: Are major boundary choices and exceptions documented in ADRs and enforced via CI fitness functions?

## Reference Files

- [introduction-and-values.md](introduction-and-values.md) — Chapters 1–2: Architecture goals, change cost, Behavior vs. Structure, Eisenhower Matrix
- [programming-paradigms.md](programming-paradigms.md) — Chapters 3–6: Structured, Object-Oriented, and Functional paradigms
- [solid-principles.md](solid-principles.md) — Chapters 7–11: SRP, OCP, LSP, ISP, DIP with bad/good/best code examples
- [component-principles.md](component-principles.md) — Chapters 12–14: Component cohesion (REP, CCP, CRP) and coupling (ADP, SDP, SAP, `I`/`A`/`D` metrics)
- [architecture-boundaries.md](architecture-boundaries.md) — Chapters 15–22: Independence, boundaries, policy level, business rules, Screaming Architecture, 4-ring Clean Architecture walkthrough
- [tactical-boundaries-and-testing.md](tactical-boundaries-and-testing.md) — Chapters 23–29: Humble Object, Partial Boundaries, Layers, `Main`, Services, Test Boundary, Clean Embedded
- [details-database-web-frameworks.md](details-database-web-frameworks.md) — Chapters 30–34 & Appendix A: DB/Web/Frameworks as details, Video Sales case study, Package by Component, Archaeology
- [evolution-and-practice.md](evolution-and-practice.md) — SA-1 to SA-5 & Practice: Selective adoption, style comparison, microservices, Conway's Law, ADRs, fitness functions, migration, anti-patterns
