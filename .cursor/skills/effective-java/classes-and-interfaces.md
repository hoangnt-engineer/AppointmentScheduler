# Classes and Interfaces (Items 15-25)

API design chapter: everything public is a promise kept forever. Shrink the API surface, prefer immutability and composition, allow inheritance only when designed for it.

## Item 15: Minimize the accessibility of classes and members
**Rule:** Give every class and member the lowest access level that works.

**Why:** information hiding lets components be built, tested, optimized, and reused independently; it makes profiler-driven tuning safe (Item 67). Public instance fields make a class non-thread-safe (no way to lock/validate writes). Only exception: `public static final` constants of primitives or immutable objects.

| Level | Visible to | Note |
|---|---|---|
| `private` | declaring class | default choice |
| package-private | same package | still implementation detail; OK to open up from private for tests |
| `protected` | package + subclasses | already public API, supported forever; keep rare |
| `public` | everywhere | permanent promise |

Top-level classes: only package-private or public. A class used by only one other class should be a private static nested class (Item 24). Overriding methods cannot lower access. Java 9 modules: `exports` in `module-info.java` decides visible packages (largely advisory on the classpath; enforced for the JDK).

```java
// Bad: anyone can modify elements
public static final Thing[] VALUES = { ... };
// Good
private static final Thing[] PRIVATE_VALUES = { ... };
public static final List<Thing> VALUES = List.of(PRIVATE_VALUES);   // List.of rejects null
public static Thing[] values() { return PRIVATE_VALUES.clone(); }   // or return a copy
```
**Pitfalls:** non-empty arrays are always mutable (IDE-generated array getters are a hole; SpotBugs `MS_MUTABLE_ARRAY`); private fields can still leak via `Serializable` (Items 86, 87); package-private for tests OK, public/protected only for tests is not; `Collections.unmodifiableList` is only a view, `List.copyOf` copies. Lowering access later breaks old clients with `IllegalAccessError` at runtime. Constantly opening private to package-private suggests badly split classes. Production shape: `api` package exports an interface + static factory, `internal` package holds `DefaultX`; without JPMS enforce with an ArchUnit test.
**Java 10-21:** `sealed` (17) limits subclasses without `final`; `List.of`/`List.copyOf`; nestmates (11, JEP 181) remove hidden `access$000` bridges; JDK internals strongly encapsulated from 16/17 (JEP 396/403), use `--add-opens` for legacy reflection.

## Item 16: In public classes, use accessor methods, not public fields
**Rule:** Public classes expose getters (setters only when truly needed), never mutable fields.

**Why:** public fields compile to `getfield`, fixing name/type in client bytecode: cannot change representation, add validation, or react to reads (rename or remove causes `NoSuchFieldError`). Getters compile to `invokevirtual`; HotSpot inlines trivial ones, so cost is ~zero. Exception: package-private or private nested classes may expose fields.
```java
public record GeoPoint(double lat, double lon) {
    public GeoPoint {   // compact constructor enforces invariants
        if (lat < -90 || lat > 90) throw new IllegalArgumentException("lat " + lat);
        if (lon < -180 || lon > 180) throw new IllegalArgumentException("lon " + lon);
    }
}
```
**Pitfalls:** `java.awt.Point`/`Dimension` expose fields (a performance problem that can never be fixed, Item 67); public final fields are less harmful but still lock representation; getters returning mutable fields (`Date`, `List`, arrays) still leak (Item 50); Lombok `@Data` getters/setters on everything is a public field in method clothing. A DTO with a public `quantity` took 40+ edits to add validation.
**Java 10-21:** records (16) are transparent data carriers (private final fields, accessors `x()`), shallowly immutable; Jackson supports records from 2.12; record patterns (21) deconstruct in `switch`/`instanceof`.

## Item 17: Minimize mutability
**Rule:** Make classes immutable unless there is a very strong reason; otherwise limit mutability as much as possible.

**Five rules:** no mutators; class cannot be extended (`final` or private constructor + factories); all fields `final`; all fields `private`; exclusive access to mutable components (defensive copies in constructor, accessors, `readObject`).

**Why:** one state, always valid; thread-safe, freely shared (cache via `Money.ZERO`, internal sharing like `BigInteger.negate` reusing the magnitude array); no defensive copy/`clone`/copy constructor needed; safe as map keys; failure atomicity for free (Item 76); good building blocks. JMM (JLS 17.5): if `this` does not escape the constructor, any thread seeing the reference sees correct final fields (a barrier is inserted at the end of the constructor); non-final fields get no such guarantee. `String.hashCode` caches in a non-final field (racy single-check, safe because `int` writes are atomic and result is idempotent).

**Drawback:** a distinct object per value (`BigInteger.flipBit` copies a million bits vs `BitSet.flip` O(1)). Fix: offer multi-step operations, or a mutable companion (`String`/`StringBuilder`).
```java
public final class Money {
    public static final Money ZERO = new Money(0);
    private final long cents;
    private Money(long cents) { this.cents = cents; }
    public static Money of(long cents) { return cents == 0 ? ZERO : new Money(cents); }
    public Money plus(Money m) { return new Money(cents + m.cents); }   // "plus", not "add"
}
public record Invoice(String id, List<Money> lines) { public Invoice { lines = List.copyOf(lines); } }
```
**Pitfalls:** `BigInteger`/`BigDecimal` are non-final: from untrusted sources use `val.getClass() == BigInteger.class ? val : new BigInteger(val.toByteArray())`; immutable `Serializable` classes need a defensive `readObject` (Item 88); `this` escaping from the constructor (listener, thread start) voids the final-field guarantee; record with a `List` not wrapped in `List.copyOf` stays mutable; a settable key field changed after insertion corrupts `HashMap` (hash changes, entry lost). When a class cannot be immutable: make fields `private final` by default, establish all invariants in the constructor, no separate `init()`; lazily computed caches (hash) are fine; `CountDownLatch` is mutable but minimal-state, no reset.
**Java 10-21:** records are the shortest shallow-immutable value object; `java.time` over `Date`; `Stream.toList()` (16) is unmodifiable; Valhalla value classes are not yet released.

## Item 18: Favor composition over inheritance
**Rule:** Do not extend ordinary concrete classes across packages. Hold a private instance field and forward to it (wrapper/decorator).

**Why:** implementation inheritance breaks encapsulation: subclasses depend on the superclass's undocumented self-use and it changes between releases. Inheritance is safe within a package under one team's control, or when the superclass is designed and documented for it (Item 19). Interface inheritance is fine.

Classic failure:
```java
class InstrumentedHashSet<E> extends HashSet<E> {
    private int addCount = 0;
    @Override public boolean add(E e) { addCount++; return super.add(e); }
    @Override public boolean addAll(Collection<? extends E> c) { addCount += c.size(); return super.addAll(c); }
}
s.addAll(List.of("Snap", "Crackle", "Pop")); s.getAddCount(); // 6, not 3
```
`HashSet.addAll` is inherited from `AbstractCollection.addAll`, which calls `add` per element (self-use, dynamic dispatch to the override). Dropping the `addAll` override "fixes" it only by relying on an undocumented detail.
```java
public class ForwardingSet<E> implements Set<E> {            // reusable forwarding class
    private final Set<E> s;
    public ForwardingSet(Set<E> s) { this.s = s; }
    public boolean add(E e) { return s.add(e); }
    public boolean addAll(Collection<? extends E> c) { return s.addAll(c); }  // ...forward all Set methods
}
public class InstrumentedSet<E> extends ForwardingSet<E> {
    private int addCount = 0;
    public InstrumentedSet(Set<E> s) { super(s); }
    @Override public boolean add(E e) { addCount++; return super.add(e); }
    @Override public boolean addAll(Collection<? extends E> c) { addCount += c.size(); return super.addAll(c); }
}
// works with any Set: new InstrumentedSet<>(new TreeSet<>(cmp))   (Decorator pattern)
```
Production: `final class MeteredOrderRepository implements OrderRepository` wrapping a delegate; stack decorators at wiring (`new TracedOrderRepository(new MeteredOrderRepository(base, m), t)`). Subclassing a library HTTP client to count `execute()` and `executeAsync()` double-counted after an upgrade made one call the other.

**Pitfalls:**
- SELF problem: the inner object passes its own `this` to callbacks, bypassing the wrapper.
- A new superclass method in a later release can bypass subclass checks (security holes when `Hashtable`/`Vector` joined collections); a new superclass method colliding with a subclass method breaks compilation or silently overrides.
- JDK violations: `Stack extends Vector`, `Properties extends Hashtable` (`get` vs `getProperty` differ).
- Wrapper `equals` against the wrapped object is often asymmetric.
- Inherit only for true is-a relationships; inheriting also inherits all flaws of the superclass API.
**Java 10-21:** Guava `ForwardingSet`/`ForwardingList`; Lombok `@Delegate`; `SequencedCollection` (21) adds default methods (`reversed()`, `addFirst()`) that a non-overriding hand-written wrapper runs on itself instead of forwarding.

## Item 19: Design and document for inheritance or else prohibit it
**Rule:** Either document self-use of overridable methods and provide sensible hooks, or forbid inheritance.

**If allowing:**
- For each public/protected method document which overridable methods it calls, in what order, and effects (Javadoc `@implSpec`); a deliberate exception to "document what, not how".
- Provide selected `protected` hooks (e.g. `AbstractList.removeRange`); each is a commitment. Test by writing subclasses (about three, at least one by someone else). Unused protected members should be private.
- Constructors (also `clone()` and `readObject()`) must not call overridable methods.

```java
class Super { Super() { overrideMe(); } public void overrideMe() {} }
final class Sub extends Super {
    private final Instant instant;
    Sub() { instant = Instant.now(); }
    @Override public void overrideMe() { System.out.println(instant); }  // prints null first
}
```
Why: `Super()` runs before `Sub`'s field initialization; `invokevirtual` dispatches to `Sub.overrideMe()` with `instant` still `null`. Calling private, final, or static methods is safe; move bodies into a private helper.
```java
public abstract class ImportJob {
    /** @implSpec Calls {@link #validate(Row)} per row in read order, then {@link #persist(List)} once with valid rows. */
    public final ImportResult run(Path file) { ... }   // final template method
    protected abstract boolean validate(Row row);      // hook 1
    protected abstract void persist(List<Row> rows);   // hook 2
}
```
**If not designed for inheritance:** declare `final`, or private/package-private constructors + static factories; users extend via wrappers (Item 18). If forced, ensure the class never calls its own overridable methods.
**Pitfalls:** `Serializable` inheritable class: `readResolve`/`writeReplace` must be `protected` (private is silently ignored by subclasses); implementing `Cloneable`/`Serializable` on a design-for-inheritance class burdens subclasses (Items 13, 86); removing `final` later breaks no one, adding it breaks every subclass. A base constructor calling `configure()` overridden by a subclass using an unassigned field caused production NPE.
**Java 10-21:** sealed classes (17) give controlled inheritance; records and enums are implicitly final; Spring/Hibernate need non-final classes for proxies (prefer interface proxies; Kotlin `allopen`). Flexible constructor bodies (JEP 513, final in 25) allow assigning own fields before `super(...)`, but calling overridable methods in constructors is still bad design.

## Item 20: Prefer interfaces to abstract classes
**Rule:** Define types with interfaces; provide a skeletal implementation (default methods or `AbstractX`) to ease implementation.

**Why interfaces:** can be added to existing classes (`Comparable`, `Iterable`, `AutoCloseable`); ideal for mixins; allow non-hierarchical types (`SingerSongwriter extends Singer, Songwriter` vs 2^n classes); fit wrappers (Item 18). Invocation via `invokeinterface` is not slow (JIT inline caches).
```java
static List<Integer> intArrayAsList(int[] a) {   // Adapter via skeleton: only get, set, size
    Objects.requireNonNull(a);
    return new AbstractList<>() {
        @Override public Integer get(int i) { return a[i]; }
        @Override public Integer set(int i, Integer val) { int old = a[i]; a[i] = val; return old; }
        @Override public int size() { return a.length; }
    };
}
```
**Skeletal implementation (Template Method):** abstract a few primitive methods, implement the rest on top (`AbstractCollection/List/Set/Map`), named `AbstractInterface`. A class that cannot extend the skeleton can implement the interface directly or forward to a private inner class extending the skeleton (simulated multiple inheritance). `AbstractMap.SimpleEntry` is a *simple implementation* (usable as-is), not a skeleton.
```java
public interface Notifier { void send(Message m); default void sendAll(Collection<Message> ms) { ms.forEach(this::send); } }
public abstract class AbstractNotifier implements Notifier {      // shared stateful part: retry + metrics
    private final RetryPolicy retry;
    protected AbstractNotifier(RetryPolicy retry) { this.retry = retry; }
    @Override public final void send(Message m) { retry.run(() -> doSend(m)); }
    protected abstract void doSend(Message m);
}
```
Default method resolution: class (incl. superclass) wins over default; more specific interface wins; otherwise ambiguity forces an override, may call `A.super.m()`. Defaults cannot define `equals`/`hashCode`/`toString`; interfaces have no instance fields or non-public members; do not add defaults to interfaces you do not own. Abstract classes remain right for state, constructors, non-public members (`AbstractMapEntry`).
**Pitfalls:** skeletons are design-for-inheritance (Item 19, `@implSpec`). Use interfaces (`List`, not `ArrayList`) in public parameters and returns.
**Java 10-21:** private interface methods (9) share code among defaults; sealed interface + records (17, 21) give algebraic types and exhaustive `switch`.

## Item 21: Design interfaces for posterity
**Rule:** Avoid adding default methods to published interfaces unless critical; test new interfaces thoroughly before release.

**Why:** a default method is injected into every implementation its author never saw. Compiling is not working: Java 8 `Collection.removeIf` (iterator-based) ran without locking in Apache Commons `SynchronizedCollection` (compiled pre-Java 8, binary compatible), breaking its sync promise (`ConcurrentModificationException` or silent corruption). The JDK overrode it in `Collections.synchronizedCollection`, third parties could not in time. Defaults cannot preserve every implementation's invariants. Still fine for new interfaces (Item 20); you still cannot remove methods or change signatures without breaking clients. Test new interfaces with at least three implementations and several clients.
```java
// Bad: guessing refund behavior in a default on a published SPI
default Receipt refund(RefundRequest r) { return charge(r.asNegativeCharge()); }
// Good: new capability interface, runtime check
public interface RefundCapable { Receipt refund(RefundRequest r); }
if (p instanceof RefundCapable rc) return rc.refund(r);
// Best: capability declaration from v1 + shared contract tests for every plugin
Set<Capability> capabilities();
```
**Pitfalls:** hand-written wrappers not overriding a new default run it on the wrapper, not the delegate; a new default colliding in name with a different return type breaks implementers' compilation. Source and binary compatibility do not imply behavioral compatibility. First release is the cheapest to fix (beta, `@Beta`/incubating).
**Java 10-21:** `SequencedCollection` (21) was added cautiously but can still clash with classes having `getFirst()`/`reversed()` of other types; check compatibility with japicmp/revapi in CI.

## Item 22: Use interfaces only to define types
**Rule:** An interface says what clients can do with an instance. Do not use interfaces to hold constants.

```java
// Bad: constant interface leaks implementation detail into the API
public interface PhysicalConstants { double AVOGADROS_NUMBER = 6.022_140_857e23; }
class Calc implements PhysicalConstants { ... }
// Good: noninstantiable utility class (or constant in the related class, e.g. Integer.MAX_VALUE; enum for enumerated values, Item 34)
public final class PhysicalConstants { private PhysicalConstants() {} public static final double AVOGADROS_NUMBER = 6.022_140_857e23; }
```
**Why:** constant interfaces become permanent API (binary compatibility) and pollute subclass namespaces. `java.io.ObjectStreamConstants` is a JDK mistake. Underscores in numeric literals (Java 7) for 5+ digits.
**Pitfalls:** `static final` primitives/Strings assigned from constant expressions are compile-time constants copied into client bytecode (`ldc`): changing the value and shipping a new JAR without recompiling clients leaves the old value silently (a VAT change 10% -> 8% still computed at 10% in two services). Public constants must be truly constant; business values belong in typed configuration.
**Java 10-21:** Spring Boot binds `@ConfigurationProperties` into records via constructor binding (no `@ConstructorBinding` needed from Boot 3.0 with a single constructor). To avoid inlining, initialize through a method (e.g. `Integer.valueOf(...)`) or a static block.

## Item 23: Prefer class hierarchies to tagged classes
**Rule:** Replace a "tag" field plus `switch` with a class hierarchy.

```java
// Bad: tagged class
class Figure {
    enum Shape { RECTANGLE, CIRCLE }
    final Shape shape; double length, width; double radius;
    double area() { switch (shape) { case RECTANGLE: return length * width; case CIRCLE: return Math.PI * radius * radius; default: throw new AssertionError(shape); } }
}
// Good
abstract class Figure { abstract double area(); }
class Circle extends Figure { final double radius; ... @Override double area() { return Math.PI * radius * radius; } }
class Rectangle extends Figure { final double length, width; ... }
class Square extends Rectangle { Square(double side) { super(side, side); } }
```
**Why tagged is bad:** mixed implementations, every instance carries unused fields, fields cannot be `final`, constructors must set tag and fields by hand without compiler help, adding a kind means editing every `switch` (miss one: runtime error), the type does not say which kind it is. Conversion: abstract root with one abstract method per tag-dependent operation, shared code on the root, one subclass per kind.

**Java 17/21 version:** sealed + record + exhaustive `switch`:
```java
sealed interface Figure permits Circle, Rectangle {}
record Circle(double r) implements Figure {}
record Rectangle(double l, double w) implements Figure {}
double area(Figure f) {
    return switch (f) {   // exhaustive, no default
        case Circle c -> Math.PI * c.r() * c.r();
        case Rectangle(double l, double w) -> l * w;   // record pattern
    };
}
```
Records are final so `Square` cannot extend `Rectangle`: it is a separate branch. Sealed + switch suits stable type sets with changing operations; class hierarchy with abstract methods suits changing type sets. JVM stores `PermittedSubclasses` and throws `IncompatibleClassChangeError` for non-permitted subclasses (enforced at runtime, unlike advisory modules); adding a subtype yields compile errors in every non-exhaustive `switch` (hidden `MatchException` branch covers separate compilation, 21). Pattern `switch` compiles to `invokedynamic` (`SwitchBootstraps.typeSwitch`).
**Pitfalls:** adding `default` to a `switch` on a sealed type disables exhaustiveness checking (a missed `PARTIALLY_REFUNDED` case fell into a logging-only `default` for two weeks); subclasses of sealed must be `final`, `sealed`, or `non-sealed` (reopens inheritance) and in the same module (or package); use Jackson `@JsonTypeInfo`/`@JsonSubTypes` so the tag stays only in the wire format. Unnamed variable `_` (final in 22): `case Rectangle(var l, _)`.

## Item 24: Favor static member classes over nonstatic
**Rule:** A nested class that does not need an enclosing instance must be `static`.

| Kind | Trait | Use when |
|---|---|---|
| Static member class | ordinary class nested, can access outer private members | public helper (`Calculator.Operation`), private component (map `Entry`) |
| Non-static member class | tied to an enclosing instance (`Outer.this`) | adapters/views: iterator, `keySet()`, `values()` |
| Anonymous class | declared and instantiated in place, no `instanceof` | short (< ~10 lines); mostly replaced by lambdas (Item 42) |
| Local class | named class inside a method | rare, reuse within one method |

**Why:** a non-static class holds a hidden `this$0` reference (extra 4-8 bytes per instance, hidden cost) and keeps the outer object (and everything it references) alive while the inner object is reachable (cache, listener, executor): hard-to-find memory leaks (Item 7). Anonymous classes and lambdas in instance methods also capture the outer object if they use its members (a lambda only when its body uses `this` or instance members).
```java
// Bad: UploadTask (non-static) pins ReportJob.this and its hundreds of MB rawData in a scheduled executor
class UploadTask implements Runnable { public void run() { uploader.upload(reportId); } }
// Good: static nested class holds only what it needs
private static final class UploadTask implements Runnable { ... }
// Best: lambda capturing locals only
var up = this.uploader; var id = this.reportId;
ex.scheduleAtFixedRate(() -> up.upload(id), 0, 1, TimeUnit.HOURS);
```
**Pitfalls:** forgetting `static` compiles and runs without warning (SpotBugs `SIC_INNER_SHOULD_BE_STATIC`, Error Prone `ClassCanBeStatic`); public/protected member class static-ness is API; in heap dumps look for `this$0` on the retention path. Anonymous classes cannot extend a class and implement an interface at once, nor implement several interfaces; clients only call supertype methods. Default nested kind: `static`.
**Java 10-21:** nested records, enums, interfaces are implicitly static; `this` in a lambda is the enclosing instance (unlike an anonymous class); Java 16 allows static members in inner classes; recent `javac` may omit unused `this$0` but do not rely on it.

## Item 25: Limit source files to a single top-level class
**Rule:** Never put more than one top-level class or interface in a source file.

**Why:** with duplicates across files, the result depends on compile order. `Utensil`/`Dessert` defined in both `Utensil.java` and `Dessert.java`: `javac Main.java Dessert.java` errors with duplicate class; `javac Main.java` prints `pancake`; `javac Dessert.java Main.java` prints `potpie`. (Also compile-time constants are inlined, Item 22.)
```java
// Fix: one top-level class per file; helpers used by one class become static member classes (can be private)
public class Test {
    public static void main(String[] args) { System.out.println(Utensil.NAME + Dessert.NAME); }
    private static class Utensil { static final String NAME = "pan"; }
    private static class Dessert { static final String NAME = "cake"; }
}
```
**Pitfalls:** errors appear only on some machines or build setups; enforce with Checkstyle `OneTopLevelClass`.
**Java 10-21:** Java 11 source-launcher (`java Main.java`, JEP 330) allows multiple classes in one file; Java 22 (JEP 458) extends to multi-file programs. Rule still holds for real projects.

## Solution Architect takeaways: Chapter 4
- **Conventions:** each module has an `api` package (interfaces, immutable records, enums, exceptions, static factories; no implementation classes in public signatures; use `List`/`Map` types) and an `internal` package (JPMS `exports` or ArchUnit). Default `private`/`final`; `protected` is API and reviewed like public. Value objects, DTOs, events, commands, config: immutable records with `List.copyOf`/`Map.copyOf` in compact constructors (JPA entities: controlled exception, package-private setters or domain methods). No inheritance from concrete third-party classes (decorators via interfaces); open classes need `@implSpec` + a subclass test. Closed type sets (states, events, results, business errors): `sealed interface` + records, no `default` in `switch` on them. No constant interfaces; compile-time constants only for never-changing values; business values are typed config. No default methods on externally published interfaces without a behavioral-compatibility review (new interface or capability flag instead). Nested classes static by default. Shared libraries run japicmp/revapi in CI.
- **Inheritance policy tree:** no subclass needed -> `final`/record/enum; known subclasses you own -> `sealed` + `permits`; only reuse behavior -> interface + decorator; otherwise design for inheritance (`@implSpec`, protected hooks, subclass tests).
- **Trade-offs:** inheritance (same package/team, real is-a) vs composition (reuse, logging/metrics/cache; avoid with `this`-callback frameworks); interface vs abstract class (state/constructors/non-public members need abstract class; interfaces are hard to evolve safely); record vs hand-written immutable class (hand-written to hide representation, cache factories, derived fields, JPA); final vs sealed vs open; sealed+`switch` (stable types, changing operations) vs polymorphic methods (changing types); default method vs new interface; JPMS (enforced at runtime, widely distributed libraries) vs internal package + ArchUnit (normal Spring Boot apps); static nested vs inner vs lambda.
- **ADR candidates:** (1) classes final by default, sealed for closed type sets, ban `default` in sealed `switch`, proxy-needing classes are listed exceptions (Mockito inline mock maker default since 5); (2) module API surface = interfaces, records, static factories only, ArchUnit bans `..internal..` imports, japicmp in CI, incompatible change = major version.
- **Review checklist:** lowest access? members opened only for tests? public instance fields or public static final arrays/mutable objects? getters returning arrays/`Date`/internal collections? records with collections not copied? `this` escape or overridable calls in constructors? new class extending concrete library class? non-final class without `@implSpec`/subclass test? implementation types in public signatures? new default methods on externally implemented interfaces? interface with only constants? "type"/"kind" field with partial fields? `default` in `switch` on sealed/enum? nested class missing `static`, or long-lived inner/anonymous/lambda? one top-level class per file? japicmp breaks?
- **Detection tools:** SpotBugs `MS_MUTABLE_ARRAY`, `EI_EXPOSE_REP(2)`, `SIC_INNER_SHOULD_BE_STATIC(_ANON)`; Sonar `java:S2386`, `S1104`, `S1214`; Checkstyle `VisibilityModifier`, `DesignForExtension`, `FinalClass`, `InterfaceIsType`, `OneTopLevelClass`; PMD `MethodReturnsInternalArray`, `ConstructorCallsOverridableMethod`, `ConstantsInInterface`; Error Prone `ClassCanBeStatic`, `@Immutable`; ArchUnit for module boundaries and inheritance whitelists; japicmp/revapi for API compatibility.
