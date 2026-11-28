# Creating and Destroying Objects (Items 1-9)

## Item 1: Consider static factory methods instead of constructors
**Rule:** Provide a static method returning an instance, instead of or alongside public constructors.

**Why (advantages):**
- Has a name: `BigInteger.probablePrime(bits, rnd)` beats `new BigInteger(bits, certainty, rnd)`.
- Not required to create a new object: caching, singleton, non-instantiable, `a.equals(b)` iff `a == b` (`Boolean.valueOf(true)`).
- Can return any subtype, hiding the implementation class (`Collections` has ~45 implementations behind factories).
- Returned class can vary by arguments (`EnumSet.noneOf` -> `RegularEnumSet` up to 64 elements, else `JumboEnumSet`).
- Returned class need not exist when the factory is written (service provider frameworks such as JDBC; use `ServiceLoader`).

**Drawbacks:** no public/protected constructor means no subclassing (pushes you to composition, Item 18); hard to find in docs, so use conventional names:

| Name | Meaning | Example |
|---|---|---|
| `from` | one-parameter conversion | `Date.from(instant)` |
| `of` | aggregate of several parameters | `EnumSet.of(JACK, QUEEN, KING)` |
| `valueOf` | wordier `from`/`of` | `BigInteger.valueOf(Integer.MAX_VALUE)` |
| `instance`/`getInstance` | instance by params, may be shared | `StackWalker.getInstance(opts)` |
| `create`/`newInstance` | guarantees a new instance | `Array.newInstance(cls, len)` |
| `getType`/`newType`/`type` | factory lives in another class | `Files.newBufferedReader` |

```java
// Bad: constructors are unnamed, every call allocates
public Money(long amount, String currency)
public Money(String raw)          // "100 VND"? "VND100"?
// Good
public static Money of(long minorUnits, Currency c) { return minorUnits == 0 ? zero(c) : new Money(minorUnits, c); }
public static Money parse(String text) { ... }
// Best (Java 17+): sealed interface + records, factory returns the right subtype
public sealed interface PaymentMethod permits Card, Wallet, BankTransfer {
    static PaymentMethod from(PaymentRequestDto dto) {
        return switch (dto.type()) {
            case "CARD" -> new Card(dto.token());
            case "WALLET" -> new Wallet(dto.walletId());
            default -> throw new IllegalArgumentException("Unknown type: " + dto.type());
        };
    }
}
```
**Pitfalls:** `Integer.valueOf` caches -128..127, so `Integer c = 128, d = 128; c == d` is false. Comparing `Long` ids with `==` passes tests with small ids and fails in production: use `Objects.equals` or primitive `long` (Error Prone `BoxedPrimitiveEquality`). Not the GoF Factory Method pattern.
**Java 10-21:** `List.of`, `Map.of`, `Optional.of`, `Path.of` follow this idiom. Sealed interfaces give a closed set of subtypes and `switch` pattern matching (21) checks exhaustiveness at compile time. Records can add static factories next to the canonical constructor.

## Item 2: Use a builder when faced with many constructor parameters
**Rule:** With about 4+ parameters, especially optional or same-typed ones, use the Builder pattern.

**Why:** Telescoping constructors force meaningless values (`new NutritionFacts(240, 8, 100, 0, 35, 27)`) and allow swapped same-type arguments. JavaBeans (no-arg constructor + setters) leaves objects half-built, prevents immutability, and is not safely published across threads (non-final fields have no JMM guarantee). A builder assigns `final` fields in a private constructor; JLS 17.5 guarantees final-field visibility once the constructor finishes (as long as `this` does not escape).

```java
NutritionFacts cocaCola = new NutritionFacts.Builder(240, 8)   // required params in builder constructor
    .calories(100).sodium(35).carbohydrate(27).build();
```
- Validate params in builder setters; validate multi-field invariants in the private constructor called by `build()`, after copying fields (Item 50).
- Class hierarchies: `abstract static class Builder<T extends Builder<T>>` with abstract `self()` (simulated self-type) and covariant `build()` return.
- A builder can be reused to create several objects and can fill fields between builds (e.g. serial numbers).

**Pitfalls:** extra object and verbosity; if the class will likely grow parameters, start with a builder. Lombok `@Builder` does not enforce required fields (`null` slips through): validate in the constructor. Swapped same-type String ids (`userId`, `orderId`) compile silently: use dedicated types (`record UserId(String value)`).
**Java 10-21:** records give immutability and a compact constructor for validation/defensive copy (`cc = List.copyOf(cc)`) but no named/optional parameters, so large records still get a builder (hand-written, Lombok, annotation processor). No official "withers" for records yet.

## Item 3: Enforce the singleton property with a private constructor or an enum type
**Rule:** Private constructor plus one exposed instance; best is a single-element enum.

| Approach | Pro | Con |
|---|---|---|
| `public static final INSTANCE` | simple, obvious | reflection (`setAccessible`) can create another; serialization needs `readResolve` |
| static factory `getInstance()` | can change policy later (per-thread instance); usable as `Supplier` (`Elvis::getInstance`) | same as above |
| single-element enum | concise, serialization and reflection safe | cannot extend another class (can implement interfaces) |

```java
public enum Elvis { INSTANCE; public void leaveTheBuilding() { ... } }
```
**Why:** `static final` initialization runs once in `<clinit>` under the JVM class-init lock (JLS 12.4.2): no `synchronized`/double-checked locking needed. `Constructor.newInstance` rejects enums; enums serialize by name and come back via `Enum.valueOf`.

```java
// Bad: racy lazy singleton
public static ConfigHolder getInstance() { if (instance == null) instance = new ConfigHolder(); return instance; }
// Good: lazy holder idiom
private static final class Holder { static final ConfigHolder INSTANCE = new ConfigHolder(); }
public static ConfigHolder getInstance() { return Holder.INSTANCE; }
// Best: enum implementing an interface, so clients depend on the interface and tests can substitute
public enum SystemClock implements Clock { INSTANCE; public Instant now() { return Instant.now(); } }
```
**Pitfalls:** singletons are hard to test unless they implement an interface; for options 1-2 `implements Serializable` is not enough: make fields `transient` and add `readResolve()` returning `INSTANCE` (Item 89); "one instance" holds per classloader only; in Spring let the container manage singleton-scoped beans and inject them (Item 5); "only one in the cluster" is a distributed problem (DB lock, ShedLock, leader election).

## Item 4: Enforce noninstantiability with a private constructor
**Rule:** Utility classes of only static members get a private constructor.

**Why:** Without one, the compiler generates a public default constructor. `abstract` does not help (still subclassable/instantiable and suggests inheritance design).
```java
public final class DateUtils {
    private DateUtils() { throw new AssertionError("No instances"); } // comment the idiom: it is counter-intuitive
    public static String toIso(LocalDate d) { return d.format(DateTimeFormatter.ISO_LOCAL_DATE); }
}
```
Side effect: class cannot be subclassed. Best: put the static method in an interface you own (`OrderIds.newId()`); if it needs config/dependencies (clock, locale), make it an injected bean (Item 5).
**Java 10-21:** static methods in interfaces (Java 8) can replace some utility classes; Lombok `@UtilityClass`; Sonar flags utility classes missing a private constructor.

## Item 5: Prefer dependency injection to hardwiring resources
**Rule:** If behavior depends on an underlying resource, pass it in via constructor, static factory, or builder. Do not use static utilities or singletons for such classes.

```java
// Bad: hardwired dictionary
private static final Lexicon dictionary = new EnglishLexicon();
// Good
public SpellChecker(Lexicon dictionary) { this.dictionary = Objects.requireNonNull(dictionary); }
// Variant: pass a resource factory, ideally Supplier<? extends Tile> (bounded wildcard, Item 31)
public Mosaic create(Supplier<? extends Tile> tileFactory) { ... }
```
**Why:** flexibility (languages, domain dictionaries), reuse, testability (fake resources, `Clock.fixed(...)` instead of `LocalDateTime.now()`), immutability. Adding a setter to swap the dependency is error-prone and not concurrency-safe. Dagger/Guice/Spring only reduce wiring boilerplate; DI-friendly APIs move to a framework easily.
**Pitfalls:** field injection (`@Autowired` on non-final field) hides dependencies; more than 6-7 constructor dependencies means the class does too much: split it. `java.time.Clock` is the dependency most often forgotten.
**Java 10-21:** Spring 4.3+ injects a sole constructor without `@Autowired`; records are compact dependency holders.

## Item 6: Avoid creating unnecessary objects
**Rule:** Reuse an object when functionally equivalent; immutable objects are always reusable.

| Wrong | Right | Reason |
|---|---|---|
| `new String("bikini")` | `"bikini"` | literals are interned |
| `new Boolean("true")` | `Boolean.valueOf("true")` | factory returns cached object |
| `s.matches(regex)` in a hot method | `static final Pattern` | `matches` compiles the regex each call |
| `Long sum = 0L` in a loop | `long sum = 0L` | each `+=` boxes a new `Long` |

```java
private static final Pattern ROMAN = Pattern.compile("^(?=.)M*(C[MD]|D?C{0,3})(X[CL]|L?X{0,3})(I[XV]|V?I{0,3})$");
static boolean isRomanNumeral(String s) { return ROMAN.matcher(s).matches(); }
```
Book numbers: cached `Pattern` 1.1 us -> 0.17 us (~6.5x); `Long sum` vs `long sum` over `Integer.MAX_VALUE` iterations 6.3 s vs 0.59 s (~2^31 needless objects). Prefer primitive streams (`mapToLong(...).sum()`); `Math.multiplyExact` catches overflow.
**Pitfalls:** do not over-correct: small short-lived objects are cheap (young-gen GC), do not build object pools unless objects are truly heavy (DB connections); `String.split` has a fast path for simple single-char delimiters, measure before fixing; defensive copying (Item 50) matters more than saving an allocation. View objects such as `Map.keySet()` are returned as the same object in common JDK implementations.
**Java 10-21:** `DateTimeFormatter` is immutable (cache in `static final`; `SimpleDateFormat` is not thread-safe). `new Integer(...)`, `new Boolean(...)` deprecated in 9, `forRemoval` in 16 (SpotBugs `DM_NUMBER_CTOR`). Virtual threads (21) remove the need for thread pools as a reuse mechanism.

## Item 7: Eliminate obsolete object references
**Rule:** Null out references that are no longer needed, but only where the class manages its own memory.

```java
public Object pop() {
    if (size == 0) throw new EmptyStackException();
    Object result = elements[--size];
    elements[size] = null;   // GC cannot know slots past size are garbage; reuse then NPEs early
    return result;
}
```
**Why:** GC marks everything reachable from GC roots (thread stacks, statics, JNI refs, monitors). A retained slot keeps its whole object graph alive and, aging into old gen, ends in `OutOfMemoryError`. Java "leaks" are logical leaks. `WeakReference` is not a strong path; `WeakHashMap` entries vanish when the key is unreferenced elsewhere.

**Three common sources:** classes managing their own memory (array-backed stack/pool); caches (use `WeakHashMap` only when entry lifetime follows external references to the key, else bounded eviction: `LinkedHashMap.removeEldestEntry` with `accessOrder=true` for LRU, not thread-safe; best Caffeine/Guava with `maximumSize` + TTL + stats); listeners/callbacks never unregistered (return a handle usable in try-with-resources, or hold weakly).

**Pitfalls:** nulling every variable is clutter: let variables leave scope (Item 57). `ThreadLocal` in thread pools lives forever unless `remove()` in `finally`. Static unbounded `Map` "caches" are the classic production OOM; enable `-XX:+HeapDumpOnOutOfMemoryError`, analyze with Eclipse MAT.
**Java 10-21:** JFR `OldObjectSample` finds leaks in production. With virtual threads (21) `ThreadLocal` is not retained by pools but millions of copies cost memory; Scoped Values (final in 25) share data per scope.

## Item 8: Avoid finalizers and cleaners
**Rule:** Do not use them. Implement `AutoCloseable` and require try-with-resources.

**Why:**
- No guarantee they run promptly, or at all; never use them to close files or release locks (`System.gc()` guarantees nothing).
- Exceptions thrown in a finalizer are silently swallowed, possibly leaving the object corrupt.
- Slow: ~550 ns vs ~12 ns with try-with-resources (~50x); cleaner for every instance is nearly as slow (~500 ns); as safety net only ~66 ns (~5x).
- Finalizer attack: a constructor throws, a malicious subclass resurrects the half-built object in `finalize()`. Defend with a `final` class or empty `final void finalize() {}`.
- The single low-priority Finalizer thread can fall behind, the queue grows, `OutOfMemoryError` (the book's GUI app). Finalizable objects survive at least one extra GC cycle.

**Legitimate cleaner uses:** safety net if the client forgets `close()` (like `FileInputStream`); non-critical native peers.
```java
public class Room implements AutoCloseable {
    private static final Cleaner cleaner = Cleaner.create();
    private static class State implements Runnable {      // static nested: must NOT reference Room
        int numJunkPiles;
        State(int n) { numJunkPiles = n; }
        @Override public void run() { numJunkPiles = 0; } // runs at most once, via clean() or GC
    }
    private final State state;
    private final Cleaner.Cleanable cleanable;
    public Room(int n) { state = new State(n); cleanable = cleaner.register(this, state); }
    @Override public void close() { cleanable.clean(); }
}
```
**Pitfalls:** a lambda registered with the cleaner can capture `this`, so the object never becomes garbage; cleaner behavior at `System.exit` is implementation-defined (the book's `Teenager` never prints "Cleaning room"). Real incident: file wrapper closed in `finalize()`; GC rare with a big heap, so "Too many open files" before finalizers ran. Distributed lock released in `finalize()` can hang forever: use `AutoCloseable` + idempotent `close()` (`AtomicBoolean.compareAndSet`) + TTL.
**Java 10-21:** finalization deprecated for removal (JEP 421, Java 18), disable with `--finalization=disabled` and run tests with it. FFM API (final in 22): `try (Arena arena = Arena.ofConfined()) { ... }` frees native memory deterministically.

## Item 9: Prefer try-with-resources to try-finally
**Rule:** Always use try-with-resources for resources that must be closed.

```java
try (InputStream in = new FileInputStream(src);
     OutputStream out = new FileOutputStream(dst)) {
    ... copy ...
}  // closed in reverse order; original exception preserved
```
**Why:** with nested try-finally, an exception from `close()` masks the original one. With try-with-resources the primary exception is kept and close failures are attached via `addSuppressed` (`getSuppressed()`, shown in the stack trace). `catch` can attach to the same statement. It compiles to try-finally (JLS 14.20.3); resources init in declaration order (if the second fails to init, the first is still closed), close in reverse; resource variables are implicitly final; `null` resources are skipped; `catch`/`finally` run after resources are closed. The book notes two-thirds of `close` uses in the JDK were wrong in 2007.

```java
try (Connection c = dataSource.getConnection();
     PreparedStatement ps = c.prepareStatement("select * from orders where user_id = ?")) {
    ps.setLong(1, userId);
    try (ResultSet rs = ps.executeQuery()) { return mapAll(rs); }
}
```
**Pitfalls:** `try (var r = new BufferedReader(new FileReader(p)))` declares one resource: if the `BufferedReader` constructor throws, the `FileReader` leaks, so declare each separately. Real incident: DAO closed the connection at method end, not in `finally`, so each exception leaked a pooled connection until HikariCP timed out (enable `leakDetectionThreshold`).
**Java 10-21:** Java 9: `try (existingVar)` with effectively-final variable. Java 19: `ExecutorService` is `AutoCloseable` (`close()` waits for tasks). `StructuredTaskScope` also uses try-with-resources but is still preview through Java 25.

## Solution Architect takeaways: Chapter 2
- **Creation decision tree:** immutable data -> `record` (+ builder if >4 fields or many optionals); needs cache/subtype/clear name -> static factory; many optional params -> builder; external resource -> constructor injection.
- **Team conventions:** records for value objects/DTOs; builder above 4 params; no hand-written singletons in app code (beans, constructor injection, `final` fields); `Clock`, `Random`, HTTP client, repository always injected; utility classes `final` + private constructor, stateless; every cache bounded with TTL and hit/miss metrics (ban static `Map` caches); resource-holding classes implement `AutoCloseable` with idempotent `close()`; no `finalize()` in new code, cleaners reviewed separately; `Pattern`, `DateTimeFormatter`, configured `ObjectMapper` are `static final` or shared beans.
- **Trade-offs:** public constructor (simplest, hard to evolve); static factory (evolves well, name discoverability); builder (readable, extra object); record (little code, components are public API; avoid for JPA entities or when hiding representation); singleton enum (good without DI container; app code with Spring uses beans); cleaner safety net (cost per object, nondeterministic).
- **ADR candidates:** new DTOs/value objects are records, ban `@Data`/setters on DTOs, business ids get own types (`record OrderId(String value)`); all resources via try-with-resources, Sonar `java:S2095` blocks merge, CI runs tests with `--finalization=disabled`, HikariCP `leakDetectionThreshold` in staging.
- **Review checklist:** >4 params or adjacent same-type params; wrappers compared with `==`; lazy unsynchronized `getInstance()`; `new` of HTTP client/repository/`Clock` inside services; `@Autowired` fields; `Pattern.compile`/`matches`/`new SimpleDateFormat`/`new ObjectMapper()` in hot paths; wrapper accumulators in loops; unbounded static collections; listeners without unregister; `ThreadLocal` without `remove()`; `finalize()` or cleaner capturing `this`; resources outside try-with-resources; non-idempotent `close()`.
- **Detection tools:** SpotBugs `DM_NUMBER_CTOR`, Error Prone `BoxedPrimitiveEquality`/`ReferenceEquality`, Sonar `java:S2095`, Checkstyle `HideUtilityClassConstructor`, heap dump (MAT), JFR `OldObjectSample`.
