---
name: effective-java
description: Applies Joshua Bloch's Effective Java (90 items) with Java 10-21 updates when writing, reviewing, or refactoring Java code. Use when working on object creation (factories, builders, singletons, DI), equals/hashCode/toString/Comparable, immutability and inheritance, generics, enums and annotations, lambdas and streams, method design, Optional, exceptions, concurrency, or serialization, or when the user mentions Effective Java or Bloch.
disable-model-invocation: true
---

# Effective Java

Item-by-item guidance from Effective Java (3rd ed.) with Java 10-21 updates (`var`, switch expressions, records, sealed classes, pattern matching, virtual threads). Items are numbered 1-90; each reference file has `## Item N: <title>` sections.

## How to use

**Writing code**
1. Find the situation in the decision table below.
2. Open only the linked reference file and read the matching `## Item N` section.
3. Apply the Rule; check Pitfalls and the Java 10-21 note before choosing a pre-Java-16 idiom.

**Reviewing code**
1. Scan the diff against the review checklist below.
2. For each hit, cite the item number and open its section for the Why and the fix.
3. Report findings as `Item N: problem -> fix`. Skip items that do not apply.

At the end of each reference file, "Solution Architect takeaways" lists team conventions, trade-offs, ADR candidates, review checklist, and tool detection rules for that chapter.

## Cross-cutting principles

1. **An API is a permanent promise.** Public members, serialized forms, and exception contracts cannot be taken back. Minimize accessibility, keep classes `final` or sealed unless designed for inheritance (Items 15, 17, 19, 86).
2. **Let the compiler catch errors.** Prefer generics over raw types, enums over `int` constants, `@Override`, checked/typed results, and exhaustive `switch` (Items 26, 34, 40, 28, 70).
3. **Correct first, fast later.** Measure before optimizing; avoid clever tricks, boxing traps, and speculative caching (Items 67, 6, 59).
4. **Respect contracts.** `equals`/`hashCode`/`compareTo`/`clone` have contracts other code depends on (Items 10, 11, 14).
5. **Design for the user of your API.** Static factories, builders, empty collections instead of `null`, `Optional` for return values, documented thread-safety and exceptions (Items 1, 2, 54, 55, 74, 82).
6. **Concurrency is serious.** Synchronize reads and writes, never call alien code under a lock, prefer executors and `java.util.concurrent` (Items 78, 79, 80, 81).

## Decision table

| Situation | Item(s) | Reference |
|---|---|---|
| Public constructor; 4+ constructor params; singleton; DI; resource cleanup | 1, 2, 3, 5, 9 | [creating-and-destroying-objects.md](creating-and-destroying-objects.md) |
| Avoid utility instances, unnecessary objects, memory leaks, finalizers | 4, 6, 7, 8 | [creating-and-destroying-objects.md](creating-and-destroying-objects.md) |
| Override `equals`, `hashCode`, `toString`, `clone`, `Comparable` | 10, 11, 12, 13, 14 | [methods-common-to-all-objects.md](methods-common-to-all-objects.md) |
| Field/member visibility, setters, immutability | 15, 16, 17 | [classes-and-interfaces.md](classes-and-interfaces.md) |
| Inheritance vs composition, designing for extension | 18, 19, 20 | [classes-and-interfaces.md](classes-and-interfaces.md) |
| Interface design, default methods, constant interfaces | 20, 21, 22 | [classes-and-interfaces.md](classes-and-interfaces.md) |
| Tag field + `switch`, nested classes, multiple top-level classes | 23, 24, 25 | [classes-and-interfaces.md](classes-and-interfaces.md) |
| Raw types, unchecked warnings, arrays vs lists, generic types/methods | 26, 27, 28, 29, 30 | [generics.md](generics.md) |
| Bounded wildcards (PECS), generics + varargs, heterogeneous containers | 31, 32, 33 | [generics.md](generics.md) |
| `int` constants, `ordinal()`, bit fields, enum maps | 34, 35, 36, 37 | [enums-and-annotations.md](enums-and-annotations.md) |
| Extensible enums, annotations vs naming patterns, `@Override`, marker interfaces | 38, 39, 40, 41 | [enums-and-annotations.md](enums-and-annotations.md) |
| Anonymous classes, lambdas, method references, functional interfaces | 42, 43, 44, 45 | [lambdas-and-streams.md](lambdas-and-streams.md) |
| Stream pipelines, collectors, returning streams vs collections, `parallel()` | 45, 46, 47, 48 | [lambdas-and-streams.md](lambdas-and-streams.md) |
| Parameter validation, defensive copies, signatures, overloading, varargs | 49, 50, 51, 52, 53 | [methods.md](methods.md) |
| Returning `null`/empty collections, `Optional`, Javadoc | 54, 55, 56 | [methods.md](methods.md) |
| Local variable scope, loops, standard library, `float`/`double`, boxed types | 57, 58, 59, 60, 61 | [general-programming.md](general-programming.md) |
| Strings, concatenation, interface references, reflection, native code | 62, 63, 64, 65, 66 | [general-programming.md](general-programming.md) |
| Optimization, naming conventions | 67, 68 | [general-programming.md](general-programming.md) |
| Exceptions for control flow, checked vs unchecked, standard exceptions | 69, 70, 71, 72 | [exceptions.md](exceptions.md) |
| Exception translation, documentation, messages, failure atomicity, empty `catch` | 73, 74, 75, 76, 77 | [exceptions.md](exceptions.md) |
| Shared mutable state, `volatile`, locks, alien method calls | 78, 79 | [concurrency.md](concurrency.md) |
| Threads vs executors, `wait`/`notify`, thread-safety docs | 80, 81, 82 | [concurrency.md](concurrency.md) |
| Lazy initialization, thread scheduler dependence | 83, 84 | [concurrency.md](concurrency.md) |
| Using Java serialization, `Serializable`, `readObject`, singletons, proxies | 85, 86, 87, 88, 89, 90 | [serialization.md](serialization.md) |

## Code review checklist

Creation and objects
- [ ] Constructor with many params or optional params -> builder or record (Items 1, 2)
- [ ] Hand-rolled singleton or `new` of a collaborator inside a class -> enum or injected dependency (Items 3, 5)
- [ ] `String.matches`/`Pattern.compile`/autoboxing in hot paths (Items 6, 61)
- [ ] `finalize`/`Cleaner` or manual `finally` closing -> try-with-resources (Items 8, 9)

Contracts and classes
- [ ] `equals` without `hashCode` (or vice versa); `compareTo` by subtraction (Items 10, 11, 14)
- [ ] Public mutable fields, setters without need, non-`final` classes not designed for inheritance (Items 15, 16, 17, 19)
- [ ] `extends` a concrete class only for reuse; constructor calls an overridable method (Items 18, 19)
- [ ] Tag field + `switch`; non-static inner class that does not use the outer instance (Items 23, 24)

Generics, enums, lambdas
- [ ] Raw types, unchecked warnings without `@SuppressWarnings` justification, wildcard return types (Items 26, 27, 30, 31)
- [ ] `int` constants, `ordinal()` as data, bit fields -> enum, `EnumSet`, `EnumMap` (Items 34-37)
- [ ] Anonymous classes, lambdas over three lines, `forEach` doing computation, `.parallel()` without measurement (Items 42, 43, 46, 48)

Methods and general
- [ ] Missing parameter validation or defensive copy (Items 49, 50); boolean parameters; overloads with the same arity (Items 51, 52)
- [ ] Returning `null` for collections; `Optional` as field or parameter (Items 54, 55)
- [ ] `double`/`float` for money; `==` on boxed types; string concatenation in loops (Items 60, 61, 63)

Exceptions, concurrency, serialization
- [ ] Empty `catch`, swallowed `InterruptedException`, cause lost on rethrow, infrastructure exceptions leaking upward (Items 73, 77)
- [ ] Shared mutable state without synchronization, `count++` on `volatile`, callbacks under a lock (Items 78, 79)
- [ ] `new Thread`, unbounded pools, `wait` outside a `while` loop, busy-waiting (Items 80, 81, 84)
- [ ] Missing thread-safety documentation; double-check locking without `volatile` (Items 82, 83)
- [ ] Any new `ObjectInputStream` or `Serializable` on external data (Items 85, 86)

## Modern Java (10-21) updates

| Feature (version) | Items affected |
|---|---|
| Records (16) | 10, 11, 12 (generated `equals`/`hashCode`/`toString`), 16, 17 (shallow immutability), 50 (copy in compact constructor), 87-90 (serialize through the canonical constructor) |
| Sealed classes (17) | 19 (controlled inheritance), 20, 23 (replace tagged classes), 41 (closed marker) |
| Switch expressions (14), pattern matching for `switch` (21) | 23, 34 (exhaustive enum `switch`), 52 (replace type-based overloads), 71 (result types) |
| Pattern matching `instanceof` (16) | 10 (shorter `equals`), 26 |
| `var` (10) | 57; be careful with 64 (inferred implementation type) |
| `List.of`, `List.copyOf` (10), `Stream.toList()` (16) | 15, 17, 46, 50, 54 |
| Virtual threads (21) | 6 (do not pool threads), 78, 79 (pinning with `synchronized`), 80 |
| Finalization deprecated for removal (18) | 8 |
| Serialization filters (9, 17) | 85 |

## Reference files

- [creating-and-destroying-objects.md](creating-and-destroying-objects.md): Items 1-9
- [methods-common-to-all-objects.md](methods-common-to-all-objects.md): Items 10-14
- [classes-and-interfaces.md](classes-and-interfaces.md): Items 15-25
- [generics.md](generics.md): Items 26-33
- [enums-and-annotations.md](enums-and-annotations.md): Items 34-41
- [lambdas-and-streams.md](lambdas-and-streams.md): Items 42-48
- [methods.md](methods.md): Items 49-56
- [general-programming.md](general-programming.md): Items 57-68
- [exceptions.md](exceptions.md): Items 69-77
- [concurrency.md](concurrency.md): Items 78-84
- [serialization.md](serialization.md): Items 85-90
