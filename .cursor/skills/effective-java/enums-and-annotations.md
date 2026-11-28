# Enums and Annotations (Items 34-41)

Enums are full classes: a closed set of singletons with data and behavior. Annotations replace naming conventions the compiler cannot check.

## Item 34: Use enums instead of int constants
**Rule:** When the set of constants is known at compile time, use an enum.

**Why:** int enum pattern is not type-safe (`ORANGE_NAVEL` passed where an apple is expected compiles; prints just `0`), constants are inlined into clients (changing a value needs client recompilation), no namespace. String enum pattern is worse (slow compares, typos not caught). An enum is a class with a fixed number of instances: real objects with their own type, fields, methods; no public constructor; free `equals/hashCode`, `Comparable`, `Serializable`, `values()` in declaration order. Removing a constant breaks clients visibly at rebuild. Fields must be `final`.

```java
public enum Planet {
    MERCURY(3.302e+23, 2.439e6), EARTH(5.975e+24, 6.378e6);
    private final double mass, radius, surfaceGravity;
    private static final double G = 6.67300E-11;
    Planet(double mass, double radius) { this.mass = mass; this.radius = radius; surfaceGravity = G * mass / (radius * radius); }
    public double surfaceWeight(double mass) { return mass * surfaceGravity; }
}
```
**Behavior per constant:** `switch (this)` fails at runtime when a constant is added and forgotten. Use constant-specific methods; the compiler forces implementation:
```java
public enum Operation {
    PLUS("+") { public double apply(double x, double y) { return x + y; } },
    MINUS("-") { public double apply(double x, double y) { return x - y; } };
    private final String symbol;
    Operation(String symbol) { this.symbol = symbol; }
    @Override public String toString() { return symbol; }
    public abstract double apply(double x, double y);
}
```
If you override `toString`, add `fromString` backed by a static map (`Stream.of(values()).collect(toMap(Object::toString, e -> e))`), returning `Optional`. Enum constructors cannot access static fields (not yet initialized; compile-time constants like `G` are an exception).
**Strategy enum:** when several constants share behavior, delegate to a private nested enum (`PayrollDay` -> `PayType.WEEKDAY/WEEKEND`) so adding a day forces choosing a pay type.

**Internals:** `javac` turns an enum into `final class X extends Enum<X>`; hidden constructor params `(String name, int ordinal)`; constants created in `<clinit>` in order, then `$VALUES` (thread-safe, once). `values()` returns `$VALUES.clone()` (cache in an immutable `List` in hot loops). Constant bodies are anonymous subclasses (`Operation$1`): use `getDeclaringClass()`. `valueOf` throws `IllegalArgumentException` for unknown names. Reflection cannot instantiate enums; serialization writes the name and reads via `valueOf` (no copies).
**Pitfalls:** `static final int PRIORITY_HIGH` changed from 2 to 3 stayed 2 in services not rebuilt (compile-time inlining); an enum is referenced through its field.
**Java 10-21:** `switch` expressions (14) on enums are exhaustive without `default` (missing constant = compile error), weakening the book's reason to avoid `switch` on enums; `switch` still fits adding behavior to an enum you do not own. Java 21 allows qualified `case OrderStatus.NEW` and mixing enum constants with patterns over a sealed interface.
```java
public boolean canMoveTo(OrderStatus next) {
    return switch (this) {
        case NEW -> next == PAID || next == CANCELLED;
        case PAID -> next == SHIPPED || next == CANCELLED;
        case SHIPPED, CANCELLED -> false;
    };
}
```

## Item 35: Use instance fields instead of ordinals
**Rule:** Never derive a value from `ordinal()`. Store it in a `final` field set via the constructor.

```java
// Bad: breaks silently if constants are reordered; no two constants can share a value
public int numberOfMusicians() { return ordinal() + 1; }
// Good
SOLO(1), DUET(2), ..., OCTET(8), DOUBLE_QUARTET(8), TRIPLE_QUARTET(12);
private final int numberOfMusicians;
Ensemble(int size) { this.numberOfMusicians = size; }
```
`ordinal()` is only for data structures like `EnumSet`/`EnumMap`. **Internals:** `ordinal` is a `private final int` in `Enum` set from the declaration position; `javac` isolates old-style `switch` through `$SwitchMap$` arrays built at runtime, but ordinals stored outside the JVM (DB, cache, message) get no protection: reordering gives old data new meaning.
**Pitfalls:** JPA `@Enumerated(EnumType.ORDINAL)` is the default if nothing is written; inserting `TEAM` between `FREE` and `PRO` shifted every stored plan (PRO customers billed as ENTERPRISE). Use `EnumType.STRING` (safe on reorder, breaks on rename) or best a stable code field with an `AttributeConverter` (`Plan.dbCode()`/`fromDbCode`) plus a test pinning the code list. Never send ordinals over an API.

## Item 36: Use EnumSet instead of bit fields
**Rule:** Do not use bit fields. Use `EnumSet`.

**Why:** bit fields print as numbers, cannot be iterated, are capped at 32/64 flags (`1 << 32 == 1` in Java: shift uses the low 5 bits, so the 33rd permission collided with the first). `EnumSet` is a bit vector inside with the `Set` API.
```java
public enum Style { BOLD, ITALIC, UNDERLINE, STRIKETHROUGH }
public void applyStyles(Set<Style> styles) { ... }          // accept Set, not EnumSet (Item 64)
text.applyStyles(EnumSet.of(Style.BOLD, Style.ITALIC));
```
**Internals:** `EnumSet` is abstract; factories (`noneOf`, `of`, `allOf`, `range`) choose `RegularEnumSet` (one `long`, <= 64 constants) or `JumboEnumSet` (`long[]`). Bit `i` = constant with `ordinal() == i` (legitimate ordinal use). `add` is `elements |= 1L << ordinal`; bulk ops are single OR/AND; iteration in declaration order, `toString` prints names.
**Pitfalls:** no immutable `EnumSet` (wrap in `Collections.unmodifiableSet`); `EnumSet.copyOf(Collection)` throws `IllegalArgumentException` for an empty non-`EnumSet` collection (use `noneOf` + `addAll`). Persist by constant names, not masks.
```java
public record UserPermissions(Set<Permission> granted) {
    public UserPermissions {
        EnumSet<Permission> copy = EnumSet.noneOf(Permission.class);
        copy.addAll(granted);
        granted = Collections.unmodifiableSet(copy);
    }
}
```

## Item 37: Use EnumMap instead of ordinal indexing
**Rule:** Map from enum to value: use `EnumMap`; multi-dimensional: `EnumMap<..., EnumMap<...>>`.

```java
// Bad: unchecked generic array + silent index mistakes
Set<Plant>[] plantsByLifeCycle = (Set<Plant>[]) new Set[LifeCycle.values().length];
plantsByLifeCycle[p.lifeCycle.ordinal()].add(p);
// Good
Map<LifeCycle, Set<Plant>> byLifeCycle = new EnumMap<>(LifeCycle.class);
for (LifeCycle lc : LifeCycle.values()) byLifeCycle.put(lc, new HashSet<>());
for (Plant p : garden) byLifeCycle.get(p.lifeCycle).add(p);
// stream: must specify EnumMap, else groupingBy uses HashMap (and only present keys appear)
garden.stream().collect(groupingBy(p -> p.lifeCycle, () -> new EnumMap<>(LifeCycle.class), toSet()));
```
Two-dimensional `Transition[][]` indexed by `[from.ordinal()][to.ordinal()]` becomes `Map<Phase, Map<Phase, Transition>>` built from `Transition` constants declaring `from`/`to` (adding `PLASMA` needs only constants).
**Internals:** `EnumMap` keeps `Class<K>`, `K[]` universe, `Object[] vals`; `put` is `vals[k.ordinal()] = v` (no hashing, no `Entry` objects); `null` values stored via a sentinel; iteration in ordinal order. The `Class` argument is needed because of erasure (bounded type token).
**Pitfalls:** a dashboard counted by `ordinal()` showed wrong rows after `REFUNDED` was inserted mid-enum (no compile error). Count with `merge(o.status(), 1L, Long::sum)`; pre-fill all constants with `0L` for complete, stable output.

## Item 38: Emulate extensible enums with interfaces
**Rule:** Enums cannot extend. When clients must add constants (opcodes), define an interface, have enums implement it, and write the API against the interface.
```java
public interface Operation { double apply(double x, double y); }
public enum BasicOperation implements Operation { PLUS("+") {...}, MINUS("-") {...}; ... }
public enum ExtendedOperation implements Operation { EXP("^") {...}, REMAINDER("%") {...}; ... }
// bounded type token: both an enum and an Operation
private static <T extends Enum<T> & Operation> void test(Class<T> opEnumType, double x, double y) {
    for (Operation op : opEnumType.getEnumConstants()) ...
}
// simpler: Collection<? extends Operation> (loses EnumSet/EnumMap)
```
**Downsides:** no implementation inheritance between enums (stateless shared code in `default` methods). JDK: `LinkOption` implements `OpenOption` and `CopyOption`. The book says enum extension is mostly a bad idea (extended elements are instances of the base type but not vice versa; no clean way to enumerate base + extensions); opcodes are a rare valid case.
**Internals:** an enum implicitly extends `Enum` so it cannot extend another class; enums are implicitly final (constant bodies are anonymous subclasses); `getEnumConstants()` returns `null` for non-enums and a copy otherwise.
```java
public interface ErrorCode { String code(); int httpStatus(); }
public enum CommonError implements ErrorCode { NOT_FOUND("COMMON-404", 404), ... }
public enum PaymentError implements ErrorCode { CARD_DECLINED("PAY-001", 402), ... }   // lives in the payment module
// Closed alternative: sealed interface ErrorCode permits CommonError, PaymentError, ShippingError { default boolean retryable() { ... } }
```
Open (plugins, third parties) -> plain interface; closed (exhaustive `switch`, one codebase) -> sealed interface.

## Item 39: Prefer annotations to naming patterns
**Rule:** Do not use naming conventions (JUnit 3 `test*`). Define annotations.

**Why:** typos (`tsetSafety`) silently skip the method; cannot restrict where used; cannot carry parameters. Annotations are typed metadata the compiler checks. They do not change code semantics; tools (runners, frameworks, annotation processors) act on them.
```java
@Retention(RetentionPolicy.RUNTIME)    // without it tools do not see it at runtime
@Target(ElementType.METHOD)
public @interface ExceptionTest { Class<? extends Exception>[] value(); }

@ExceptionTest({ IndexOutOfBoundsException.class, NullPointerException.class })
public static void doublyBad() { ... }
```
- Marker annotations (`@Test`): misspelling or misplacing is a compile error. A simple runner: `getDeclaredMethods()`, `isAnnotationPresent`, `invoke`, real exception from `InvocationTargetException.getCause()`.
- `@Repeatable` (Java 8) needs a container; repeated annotations are wrapped, so `isAnnotationPresent` returns false for two: use `getAnnotationsByType`.
**Internals:** `@Retention`: `SOURCE` (dropped by `javac`: `@Override`, `@SuppressWarnings`), `CLASS` (default, `RuntimeInvisibleAnnotations`, invisible to reflection), `RUNTIME` (`RuntimeVisibleAnnotations`). Annotation processors run in `javac` in rounds and can generate sources (Lombok, MapStruct, Dagger). `getAnnotation` builds a dynamic proxy, cached. Element types: primitives, `String`, `Class`, enums, annotations, arrays of these (constant pool).
**Pitfalls:** AOP on a naming pattern (`execution(* ..audit*(..))`) silently misses `aduitRefund`; use `@Audited(AuditAction.REFUND)` with an enum parameter and an ArchUnit rule that public methods in `..payment.api..` are `@Audited`. A shared `@Audited` lost `@Retention(RUNTIME)` when moved to a library, so aspects silently stopped (default is `CLASS`): test `Audited.class.getAnnotation(Retention.class).value() == RUNTIME`.
**Java 10-21:** since JDK 23 `javac` no longer auto-runs processors found on the classpath without explicit configuration (processor path or `-proc:full`): check Lombok/MapStruct builds when upgrading. Java 23 adds Markdown doc comments (`///`).

## Item 40: Consistently use the Override annotation
**Rule:** Annotate every method you think overrides with `@Override`.

```java
public class Bigram {
    private final char first, second;
    public boolean equals(Bigram b) { ... }       // overload! 26 bigrams x 10 inserts into a HashSet -> size() 260
    public int hashCode() { return 31 * first + second; }
}
```
With `@Override` the compiler reports "method does not override or implement a method from a supertype"; fix to `equals(Object o)`. Also works on interface implementations (Java 6) and re-declarations in sub-interfaces; most valuable in interfaces and abstract classes (no "abstract method not implemented" safety net). Concrete classes implementing abstract methods are already compile-checked (still advisable); IDEs warn on missing annotations.
**Internals:** `@Override` has SOURCE retention (zero runtime cost). The JVM matches by name + descriptor: `equals(LBigram;)Z` differs from `equals(Ljava/lang/Object;)Z`, so `HashSet` runs `Object.equals` (identity).
**Pitfalls:** typo `hashcode()` also silently fails to override. A cache key with `equals(CacheKey)` and `hashcode()` gave ~0% hit rate and a growing heap. Use a record, enable Error Prone `MissingOverride` and `EqualsHashCode`.

## Item 41: Use marker interfaces to define types
**Rule:** To define a type with no new methods, use a marker interface. Use a marker annotation to mark non-class/interface elements, or inside annotation-based frameworks.

**Marker interface:** defines a type, so you can write methods accepting only marked objects (compile-time errors), and can be targeted precisely (extend only the intended interface). **Marker annotation:** can mark any element (field, method, parameter, package), consistent with framework annotations (Spring `@Component`, JPA `@Entity`). JDK irony: `ObjectOutputStream.writeObject` takes `Object`, not `Serializable`, so the failure is at runtime. `Set` is almost a restricted marker interface (only refines existing method contracts).
**Choice:** applies to something other than a class/interface -> annotation; will write a method accepting only marked objects -> interface; else annotation.
**Internals:** marker interfaces live in the class's interface table; `instanceof` is a cheap JIT-friendly JVM instruction. `RUNTIME` marker annotations need reflection (`isAnnotationPresent`, parsed once and cached, costlier, unusable in signatures).
```java
public interface PiiSafe {}                                // marker interface is a type
public void logPayload(PiiSafe payload) { log.info("{}", payload); }   // passing a card DTO is a compile error
// Best: closed set
public sealed interface Loggable permits OrderSummary, HealthStatus {}
```
**Java 10-21:** a sealed interface is a closed marker: known implementers, exhaustive `switch` with record patterns (final in 21).

## Solution Architect takeaways: Chapter 6
- **Conventions:** closed compile-time value sets are enums (no int/String constants for status, type, role); enums leaving the JVM (DB, API, message, cache) go through an explicit stable `code` field, never `ordinal()`, think hard about `name()` (rename breaks data); no `@Enumerated(EnumType.ORDINAL)` including the implicit default; behavior per constant via constant-specific methods or exhaustive `switch` expressions, no `default` swallowing new constants; flags in `EnumSet`, maps in `EnumMap`, APIs accept `Set`/`Map`; every custom annotation declares explicit `@Retention` and `@Target`; `@Override` mandatory (tool-checked); types for the compiler: marker interface or sealed interface, annotations only when a framework requires or for methods/fields.
- **Trade-offs:** constant-specific method (behavior core to enum) vs `switch` expression (adding behavior to enums you do not own, or behavior of another layer); enum (singletons without per-instance data) vs sealed interface + record (cases carry different data); persist `STRING` (internal, rarely renamed) vs explicit code (long-lived data, many readers; costs a converter); open interface (plugins) vs sealed (all implementers in one codebase); marker interface (type in signatures, `instanceof` is cheap, blocks sensitive data early) vs marker annotation (methods/fields, framework needs); `EnumSet` almost always vs bitmask only for external binary protocols.
- **ADR candidates:** every persisted/sent enum has a stable code field, an `AttributeConverter`/serializer using it, a golden test pinning the code list, static analysis banning `EnumType.ORDINAL` and parameterless `@Enumerated`. Shared annotations live in one module with retention/target tests and an integration test proving each aspect actually runs.
- **Review checklist:** no `static final int/String` groups for closed sets; no `ordinal()` outside internal data structures; no `@Enumerated` without `STRING`/code converter; enum fields `final`; `switch` over enums exhaustive without masking `default`; `fromCode` returns `Optional` or throws; cache `values()` in hot loops; `EnumSet`/`EnumMap` instead of masks/arrays (no `EnumSet.copyOf` on possibly empty collections); annotations have `@Retention`/`@Target`, prefer enum/`Class` parameters; repeated annotations read via `getAnnotationsByType`; every override has `@Override` and `equals(Object)`; methods accepting "marked" objects use a marker interface type.
- **Detection:** Error Prone `MissingOverride`/`EqualsHashCode`; Sonar `java:S1161`, `java:S1206`; SpotBugs `HE_EQUALS_NO_HASHCODE`; ArchUnit/grep for `ordinal()` outside infrastructure and `@Enumerated` without `STRING`; unit tests reading meta-annotations for retention; manual review for bit fields.
