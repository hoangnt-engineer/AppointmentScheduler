# Methods (Items 49-56)

Method design: parameter validation, defensive copies, signatures, overloading, varargs, return values, documentation.

## Item 49: Check parameters for validity
**Rule:** Document each parameter's restrictions and enforce them at the start of the method.

**Why:** errors are reported at the right place with a clear message instead of failing mysteriously later, silently returning wrong results, or leaving an object corrupt. Most important for parameters stored for later use and for constructor parameters (failure shows up hours later in another thread).
```java
/** @throws ArithmeticException if m is less than or equal to 0 */
public BigInteger mod(BigInteger m) { if (m.signum() <= 0) throw new ArithmeticException("Modulus <= 0: " + m); ... }
this.strategy = Objects.requireNonNull(strategy, "strategy");   // returns the argument, assign directly
Objects.checkIndex(index, size);                                // Java 9
```
- Non-public methods may use `assert` (only runs with `-ea`).
- Exception: skip a check when it is expensive and the computation already validates (`Collections.sort` throws `ClassCastException`). Do not turn this into arbitrary limits: methods should be as general as possible.
- Public/protected methods document constraints with `@throws`; class-wide constraints ("throws NPE if null") go once in the class doc. If a computation fails with a different exception type, translate to the documented one (Item 73).

**Internals:** `assert cond;` compiles to `if (!$assertionsDisabled && !cond) throw new AssertionError();` with `$assertionsDisabled` a synthetic static final: JIT removes the branch when assertions are off. `Objects.requireNonNull` inlines to one comparison; `Objects.checkIndex` is a JVM intrinsic (JIT can merge bounds checks). Without checks a bad value is stored and the stack trace points at the use, not the origin.
```java
public record SyncConfig(Duration interval, int batchSize) {
    public SyncConfig {
        Objects.requireNonNull(interval, "interval");
        if (!interval.isPositive()) throw new IllegalArgumentException("interval must be positive: " + interval);   // isPositive: Java 18+
        if (batchSize < 1 || batchSize > 10_000) throw new IllegalArgumentException("batchSize out of range [1, 10000]: " + batchSize);
    }
}
```
**Pitfalls:** a renamed config key produced `null` stored directly in a field; the job silently never ran and an NPE appeared 3 hours later in the scheduler thread. Validate in the constructor so a bad config fails at deploy. At the system boundary (REST, queues) use Bean Validation and return 400; inside the domain validate in constructors so invalid objects never exist.
**Java 10-21:** compact record constructors are the natural place; `Objects.requireNonNullElse` (9), `checkFromToIndex`, `checkFromIndexSize` (9); helpful NPE messages (JEP 358, default since 15) name the null variable but only at the use site, so still check early.

## Item 50: Make defensive copies when needed
**Rule:** Copy mutable parameters on the way in and mutable fields on the way out. Better: use immutable components.

```java
public Period(Date start, Date end) {         // broken: end.setYear(78) or p.end().setYear(78) violates start <= end
    this.start = start; this.end = end;
}
// Fixed: copy first, then validate the copies; do not use clone() on non-final Date (malicious subclass)
public Period(Date start, Date end) {
    this.start = new Date(start.getTime());
    this.end = new Date(end.getTime());
    if (this.start.compareTo(this.end) > 0) throw new IllegalArgumentException(this.start + " after " + this.end);
}
public Date start() { return new Date(start.getTime()); }
// Best: immutable components, no copy needed
public record Period(Instant start, Instant end) {
    public Period { Objects.requireNonNull(start); Objects.requireNonNull(end); if (start.isAfter(end)) throw new IllegalArgumentException(start + " after " + end); }
}
public record Shipment(String id, List<LineItem> items) { public Shipment { items = List.copyOf(items); } }   // NPE on null elements
```
**Why copy BEFORE validating:** TOCTOU (time-of-check/time-of-use): another thread can modify the argument between check and copy; validating the copy means nobody else can change it. `this.end = end` only copies the reference (aliasing). `clone()` on a non-final parameter type can run a malicious subclass's `clone`. `List.copyOf` returns the same instance if already an immutable `List.of`/`copyOf` list, so repeated defensive copies cost almost nothing.
- Also for mutable objects used as map keys/set elements (mutating them corrupts the collection); non-empty arrays are always mutable: copy or return an immutable view.
- Copying costs; skip when mutual trust (same package) or ownership transfer, but document it. You may store `Date.getTime()` (`long`) internally.
**Pitfalls:** a cache's `getRules()` returned the internal `ArrayList` and a controller `removeIf` permanently altered it: store `List.copyOf` and return immutable lists. Convert legacy types (JPA entities, `Date`, arrays) to immutable ones at the boundary. Records are shallowly immutable; arrays as record components also need copying and record `equals` compares arrays by reference, so avoid them.
**Java 10-21:** use `Instant`/`LocalDateTime` instead of `Date`; `List.copyOf` in compact constructors.

## Item 51: Design method signatures carefully
**Rule:** A set of API design hints.
- Names follow conventions (Item 68), consistent within the package and with the Java libraries.
- Do not provide too many convenience methods: every method must pull its weight (power-to-weight ratio).
- At most four parameters; runs of same-type parameters are worst. Three ways to shorten: split into multiple methods (`list.subList(from, to).indexOf(x)` instead of a three-parameter method), helper class for parameter groups that travel together (`Card` instead of rank + suit), builder for the call.
- Parameter types: interfaces over classes (`Map`, not `HashMap`; a `HashMap` parameter forces copying when callers hold a `TreeMap`).
- Prefer two-element enums to `boolean` parameters:
```java
Thermometer.newInstance(true);                          // true means what?
Thermometer.newInstance(TemperatureScale.CELSIUS);      // clear, KELVIN can be added later; enums can carry behavior (unit conversion)
```
```java
// Bad: 7 parameters, swapped email/phone compiles; true, false unexplained
createUser("Lan", "Nguyen", "0901234567", "lan@acme.vn", true, false, attrs);
// Good
public User createUser(PersonName name, ContactInfo contact, Role role, Notification notification) { ... }
// Best: record command with validation and defaults
public record CreateUserCommand(PersonName name, ContactInfo contact, Role role, Notification notification, Map<String, String> attributes) {
    public CreateUserCommand {
        Objects.requireNonNull(name); Objects.requireNonNull(contact);
        role = Objects.requireNonNullElse(role, Role.MEMBER);
        notification = Objects.requireNonNullElse(notification, Notification.SEND_WELCOME);
        attributes = Map.copyOf(attributes);
    }
}
```
Decision flow: >4 params and always together -> record/helper class; many optional -> builder or command record; else split into orthogonal methods; boolean -> enum; concrete class param -> interface.
**Pitfalls/notes:** domain value types (`Email`, `PhoneNumber`, `OrderId`) turn "swapped two Strings" into a compile error. Each added public parameter is a backward-compatibility commitment; command records evolve more easily if callers build them via factory or builder.
**Java 10-21:** records are the neatest parameter-grouping class (16); sealed interface + records replace enums when each option needs its own data; pattern `switch` (21) checks exhaustiveness.

## Item 52: Use overloading judiciously
**Rule:** Do not export two overloads with the same number of parameters. Never overload varargs. Use different method names.

**Why:** overloads are chosen at compile time from the declared (static) type; overrides at runtime from the actual type.
```java
public static String classify(Set<?> s) { return "Set"; }
public static String classify(List<?> lst) { return "List"; }
public static String classify(Collection<?> c) { return "Unknown Collection"; }
for (Collection<?> c : collections) System.out.println(classify(c));   // "Unknown Collection" three times
```
(By contrast `Wine`/`SparklingWine`/`Champagne` overriding `name()` print the right name.)
**Internals:** JLS 15.12.2 picks overloads in three phases: (1) no boxing/unboxing/varargs, (2) allow boxing, (3) allow varargs; stops at the first phase with candidates, then picks the most specific, else "reference to X is ambiguous". The choice is hard-wired into bytecode by descriptor (`List.remove:(I)Ljava/lang/Object;`). Overrides go through `invokevirtual`/`invokeinterface` vtable/itable lookup. Implicitly typed lambdas and "inexact" method references (to overloaded methods like `System.out::println`) are ignored in applicability checks, so `submit(Runnable)` and `submit(Callable)` both remain candidates (ambiguous).

**`List.remove` trap:**
```java
Set<Integer> set = new TreeSet<>(); List<Integer> list = new ArrayList<>();
for (int i = -3; i < 3; i++) { set.add(i); list.add(i); }
for (int i = 0; i < 3; i++) { set.remove(i); list.remove(i); }
// set: [-3, -2, -1]   list: [-2, 0, 2]   (list.remove(int) removes by INDEX; fix: list.remove((Integer) i))
```
Autoboxing + generics made `remove(int)`/`remove(E)` no longer radically different.
- Good example: `ObjectOutputStream` uses `writeInt`, `writeLong` instead of overloading `write`. Constructors cannot be renamed: use static factories.
- If forced to overload, make overloads behave identically by forwarding to the general one (`String.contentEquals(StringBuffer)` calls `contentEquals((CharSequence) sb)`). Same-arity overloads are acceptable when parameter types are radically different (cannot be cast to each other, e.g. `int` and `Collection`).
```java
// Bad: notify(User) / notify(Admin extends User): a User variable that is really an Admin calls notify(User)
// Good: distinct names
public void notifyByEmail(User user); public void notifyAdminChannels(Admin admin);
// Best (21): runtime dispatch on the real type
public void notify(Recipient r) { switch (r) { case Member m -> email.send(m.email()); case Admin a -> { email.send(a.email()); slack.post(a.slack()); } } }
```
**Pitfalls:** `pendingIds.remove(order.id())` with `int id()` on `List<Integer>` removed by index (missed orders, `IndexOutOfBoundsException`); use a `Set<Long>` or `remove(Integer.valueOf(id))`, and test with ids smaller than the list size.
**Java 10-21:** pattern `switch` (final in 21) expresses `classify` in one method by runtime type: `case Set<?> s -> "Set"; case List<?> l -> "List"; default -> "Unknown Collection"`.

## Item 53: Use varargs judiciously
**Rule:** For "one or more" arguments declare a regular parameter plus varargs.
```java
static int min(int... args) { if (args.length == 0) throw new IllegalArgumentException("Too few arguments"); ... }   // runtime failure
static int min(int firstArg, int... remainingArgs) { ... }                                                           // compile-time failure when empty
```
**Perf trick:** every varargs call allocates an array. If ~95% of calls have <= 3 arguments, declare fixed-arity overloads for 0, 1, 2, 3 parameters plus a varargs overload for the rest (SLF4J `Logger.debug`, `EnumSet.of`, `List.of` fixed to 10).
```java
public void tag(String name) { record(name, NO_TAGS); }
public void tag(String name, String t1) { record(name, new String[] {t1}); }
public void tag(String name, String t1, String t2) { record(name, new String[] {t1, t2}); }
public void tag(String name, String t1, String t2, String t3, String... rest) { ... }
```
Varargs was designed for `printf` and retrofitted to reflection (Item 65). `EnumSet` uses the overload trick to compete with bit fields (Item 36).
**Internals:** `int... args` is `int[]` with `ACC_VARARGS`; the caller builds the array (`min()` allocates `new int[0]`); escape analysis may remove it but not guaranteed; generic `T...` causes heap pollution (Item 32); `Object...` also boxes primitives (`log.debug("x={} y={}", x, y)`: two `Integer`s + an array).
**Pitfalls:** `log.trace("price {} {} {} {}", a, b, c, d)` in a hot loop allocated `Object[]` and `Integer`s even with trace disabled (array built before the level check): guard with `isTraceEnabled()` or use a `Supplier` API. Do not overload varargs methods (Item 52). `foo(String...)` called with `null` passes a null array; `Arrays.asList(int[])` yields a one-element `List<int[]>`.
**Java 10-21:** `List.of`/`Set.of` have fixed overloads up to 10 elements then varargs; `Map.of` up to 10 pairs, then `Map.ofEntries(Map.Entry...)`.

## Item 54: Return empty collections or arrays, not nulls
**Rule:** Never return `null` in place of an empty collection or array.

**Why:** "no elements" already has an expression; `null` forces every caller to check and one forgotten check is an NPE that may sleep for years.
```java
return cheesesInStock.isEmpty() ? null : new ArrayList<>(cheesesInStock);       // Bad: clients write if (cheeses != null && ...)
return new ArrayList<>(cheesesInStock);                                         // Good
return cheesesInStock.isEmpty() ? Collections.emptyList() : new ArrayList<>(cheesesInStock);   // if measured: shared empty instance
return cheesesInStock.toArray(new Cheese[0]);                                   // arrays
private static final Cheese[] EMPTY_CHEESE_ARRAY = new Cheese[0];               // shared empty array if allocation matters
public record CustomerProfileDto(String id, List<AddressDto> addresses) { public CustomerProfileDto { addresses = addresses == null ? List.of() : List.copyOf(addresses); } }
```
Allocation cost rarely matters. Do not pre-size the `toArray` argument with `size()` (shown counterproductive).
**Internals:** `Collections.emptyList()`/`List.of()` return a shared immutable empty instance (no allocation). `toArray(new Cheese[0])`: the collection creates a right-sized array (JVM can skip zeroing); `toArray(new Cheese[size()])` zeroes first, and with concurrent collections a shrunk collection leaves trailing `null`s. An empty array is immutable, so a `static final` one is safe.
**Pitfalls:** a mobile app crashed on `"addresses": null` for users who skipped the address step (mapper returned null for an empty list). Apply to JSON contracts too: "always an array, possibly empty". Distinguish "unknown" from "empty" only when the domain needs it (not loaded vs loaded-none) and model it explicitly.
**Java 10-21:** `List.copyOf`/`Set.copyOf`/`Map.copyOf` (10) and `Stream.toList()` (16) return immutable empties; `toArray(IntFunction)` (11): `cheeses.toArray(Cheese[]::new)`.

## Item 55: Return Optionals judiciously
**Rule:** If a method may be unable to return a result and clients must handle that every time, return `Optional<T>`. Rarely use `Optional` in other roles.
```java
public static <E extends Comparable<E>> Optional<E> max(Collection<E> c) { return c.stream().max(Comparator.naturalOrder()); }
String lastWord = max(words).orElse("No words...");
Toy toy = max(toys).orElseThrow(TemperTantrumException::new);       // exception built only when needed
String pid = ph.parent().map(h -> String.valueOf(h.pid())).orElse("N/A");
```
| Do | Do not |
|---|---|
| return type when "absent" is a normal result | wrap collections, maps, streams, arrays, or `Optional` in `Optional` (return empty instead) |
| `OptionalInt`/`OptionalLong`/`OptionalDouble` for primitives | `Optional<Integer>` (double boxing) |
| `orElseGet(supplier)` for expensive defaults | use as map key/value or collection element |
| `map`, `flatMap`, `filter`, `ifPresent` | `get()` when unsure, return `null` from an `Optional` method |

```java
public interface CustomerRepository {
    Optional<Customer> findById(CustomerId id);                                                  // absence is normal
    default Customer getById(CustomerId id) { return findById(id).orElseThrow(() -> new CustomerNotFoundException(id)); }   // absence is a caller error
}
String greeting = repo.findById(id).flatMap(Customer::nickname).map(n -> "Hello " + n).orElseGet(() -> i18n.defaultGreeting(locale));
```
- `Optional` costs an allocation and an indirection: measure in hot code. An `Optional` field is usually a sign to split into subclasses. Book's exception: many optional primitive fields (`NutritionFacts`) may have `Optional` getters/fields; `Optional` of "minor" boxed types (`Boolean`, `Byte`, `Character`, `Short`, `Float`) is acceptable (no primitive `Optional`); performance-critical methods may return `null` or throw.
**Internals:** `Optional` is a final value-based class with one `value` field; `empty()` is a shared instance; `of(x)` allocates (scalar replacement possible after inlining, not guaranteed). `Optional<Integer>` = `Optional` wrapping `Integer` wrapping `int`; `OptionalInt` stores the `int`. Do not use `==`, synchronize, or rely on identity. It is not `Serializable`: an `Optional` field in a serializable class breaks (`NotSerializableException: java.util.Optional` after enabling session replication; revert to a nullable field with `Optional.ofNullable` getter).
**Pitfalls:** `Optional` as a method parameter gives three states for a two-state concept: use overloads or documented nullable parameters. Keep JPA entity/JSON DTO fields plain; use `Optional` only in getters or repositories.
**Java 10-21:** `Optional::stream`, `or`, `ifPresentOrElse` (9); no-arg `orElseThrow()` (10, clearer than `get()`); `isEmpty()` (11). Valhalla value classes may eliminate the allocation, not released by Java 25.

## Item 56: Write doc comments for all exposed API elements
**Rule:** Put a doc comment before every exported class, interface, constructor, method, and field.
```java
/**
 * Returns the element at the specified position in this list.
 * <p>This method is <i>not</i> guaranteed to run in constant time.
 * @param index index of element to return; must be non-negative and less than the size of this list
 * @return the element at the specified position in this list
 * @throws IndexOutOfBoundsException if the index is out of range ({@code index < 0 || index >= this.size()})
 */
E get(int index);
```
- Describe the contract: what, not how (except classes for inheritance: `@implSpec`): preconditions, postconditions, side effects.
- `@param`/`@return`: noun phrases; `@throws`: starts with "if"; no trailing period. `{@code}` for code font without HTML escaping; `{@literal}` without code font.
- Summary sentence: methods use a third-person verb ("Returns..."), classes and fields noun phrases; no two members share the same summary.
- Generics: `@param <K>`; enums: document each constant; packages: `package-info.java`; modules: `module-info.java`; annotation types: document every member.
- Always document thread-safety (Item 82) and serialized form (Item 87). Read the generated HTML. Javadoc inherits doc comments from overridden/implemented methods (`{@inheritDoc}` for partial reuse). `@implSpec` needs `-tag "implSpec:a:Implementation Requirements:"` through Java 9; `{@index}` (9) feeds the search box.
```java
/** A per-key token-bucket rate limiter. <p>Instances are thread-safe. */
public interface RateLimiter {
    /**
     * Attempts to take {@code permits} tokens for the given key without blocking.
     * @param key the client identifier; must not be null
     * @param permits the number of tokens to take; must be positive
     * @return {@code true} if the tokens were taken
     * @throws NullPointerException if {@code key} is null
     * @throws IllegalArgumentException if {@code permits} is not positive
     */
    boolean tryAcquire(String key, int permits);
}
```
Best (Java 18+/23+): `{@snippet :...}` examples checked at doc-build time, or Markdown doc comments (`///`) with `` `permits` `` and `@implSpec`.
**Pitfalls:** the summary ends at the first period followed by whitespace ("A college degree, such as B.S. or M.S." is cut after "B.S."): wrap in `{@literal}`; in `/** */`, `<`, `>`, `&` must be escaped or in `{@code}`. Run `javadoc -Xdoclint` in CI. For internal services the key contract is at the boundary (OpenAPI for REST, schemas for messages); Javadoc is still needed for shared modules.
**Java 10-21:** `@snippet` (18) replaces `<pre>{@code}</pre>`; Markdown doc comments `///` (23).

## Solution Architect takeaways: Chapter 8
- **Conventions:** public constructors/methods validate parameters on the first lines; stored parameters go through `Objects.requireNonNull` or equivalent; value objects and config are records with checks in the compact constructor; record/DTO collection fields via `List.copyOf`/`Set.copyOf`/`Map.copyOf`, never store or return internal mutable collections; `java.time` only (no `Date`/`Calendar` in new code); max 4 parameters on public methods, no `boolean` parameters in public APIs (use enums); parameter types are interfaces, return types only as concrete as the contract needs; no same-arity public overloads whose parameters can be converted into each other, never overload varargs, behavior by runtime type via override or sealed + `switch`; collections and arrays never `null` (including JSON); `Optional` only as a return type (not field/parameter/element), repositories pair `findX` (`Optional`) with `getX` (throws); every public element of shared modules has Javadoc with conditions, exceptions, thread-safety, CI runs doclint.
- **Trade-offs:** explicit checks (stored params, public APIs, constructors) vs relying on natural failures (expensive checks already done, e.g. sort); defensive copy (forced mutable types) vs immutable types (everywhere else); parameter list (<= 4 distinct types) vs record command (domain-meaningful groups) vs builder (many optionals); overload (radically different types, forwarding) vs distinct names (different behavior) vs sealed + `switch` (runtime-type branching); varargs (a few literals) vs `List` (caller already has a collection) vs fixed overloads + varargs (hot paths; each varargs call allocates); `Optional` (single value) vs empty collection (many) vs exception (absence is an error) vs `null` (extremely hot internal, documented); `boolean` vs enum (enum almost always; `setEnabled(boolean)` is fine when the name is clear).
- **ADR candidates:** common "absence policy": collections/arrays never `null` (Java and JSON), absent single value = `Optional` return, `Optional` never a field/parameter/collection element, value objects and DTOs are records with validation and copying in compact constructors, REST boundary uses Bean Validation returning 400, static analysis blocks null returns and mutable field exposure. API overloads: none by inheritance relationship, use distinct names or sealed interface + pattern `switch` (21+), `boolean` parameters become enums, methods over 4 parameters take a record command.
- **Review checklist:** every stored parameter checked? exception messages include the bad value and parameter name? constraints in `@throws`? mutable parameters (`Date`, arrays, lists) copied before validation? getters returning internal collections/arrays? `clone()` on a non-final externally supplied type? >4 parameters or adjacent same-type parameters? `boolean` in public API? overloads related by inheritance/boxing/functional interfaces? `List<Integer>.remove(int)`? varargs "at least one" enforced by a regular parameter, varargs in hot paths? `null` instead of empty collection/array? `Optional` method returning `null`, `get()` without check? `Optional` as field/parameter/element, `Optional<Integer>` instead of `OptionalInt`? Javadoc complete with thread-safety?
- **Detection:** SpotBugs `EI_EXPOSE_REP(2)`, `PZLA_PREFER_ZERO_LENGTH_ARRAYS`; Sonar `java:S2384`, `java:S1168`, `java:S107`, `java:S2789`, `java:S3655`; Checkstyle `ParameterNumber`, `MissingJavadocMethod`; `javadoc -Xdoclint:all`; Error Prone `MissingSummary`, `InvalidParam`; IntelliJ "Optional used as field or parameter type"; manual/ArchUnit for overload naming conventions.
