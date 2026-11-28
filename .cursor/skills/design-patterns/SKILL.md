---
name: design-patterns
description: Practical Java design patterns reference with modern examples (Builder, Factory, Singleton, Strategy, Observer, Template Method, Decorator, Adapter). Use when the user asks to implement a specific pattern, designs extensible or flexible components, refactors rigid code structures, or a code review suggests pattern usage.
disable-model-invocation: true
---

# Design Patterns Skill

Practical design patterns reference for Java with modern examples.

## When to Use

- User asks to implement a specific pattern
- Designing extensible/flexible components
- Refactoring rigid code structures
- Code review suggests pattern usage

---

## Quick Reference: When to Use What

| Problem | Pattern |
|---------|---------|
| Complex object construction | Builder |
| Create objects without specifying class | Factory |
| Multiple algorithms, swap at runtime | Strategy |
| Add behavior without changing class | Decorator |
| Notify multiple objects of changes | Observer |
| Ensure single instance | Singleton |
| Convert incompatible interfaces | Adapter |
| Define algorithm skeleton | Template Method |

---

## Pattern Details

- Creational Patterns (Builder, Factory Method, Singleton): see [creational.md](creational.md)
- Behavioral Patterns (Strategy, Observer, Template Method): see [behavioral.md](behavioral.md)
- Structural Patterns (Decorator, Adapter): see [structural.md](structural.md)

---

## Pattern Selection Guide

| Situation | Consider |
|-----------|----------|
| Object creation is complex | Builder, Factory |
| Need to add features dynamically | Decorator |
| Multiple implementations of algorithm | Strategy |
| React to state changes | Observer |
| Integrate with legacy code | Adapter |
| Common algorithm, varying steps | Template Method |
| Need single instance | Singleton (use sparingly) |

---

## Anti-Patterns to Avoid

| Anti-Pattern | Problem | Better Approach |
|--------------|---------|-----------------|
| Singleton abuse | Global state, hard to test | Dependency Injection |
| Factory everywhere | Over-engineering | Simple new if type is known |
| Deep decorator chains | Hard to debug | Keep chains short, consider composition |
| Observer with many events | Spaghetti notifications | Event bus, clear event hierarchy |

---

## Related Skills

- solid-principles - Design principles that patterns help implement
- clean-code - Code-level best practices
- spring-boot-patterns - Spring-specific implementations
