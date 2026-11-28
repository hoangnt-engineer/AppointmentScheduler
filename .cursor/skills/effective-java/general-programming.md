# General Programming (Items 57-68)

## Item 57: Minimize the scope of local variables
**Rule:** Declare a variable where first used, almost always with an initializer. Prefer `for` to `while`.

```java
Iterator<Element> i = c.iterator();
while (i.hasNext()) doSomething(i.next());
Iterator<Element> i2 = c2.iterator();
while (i.hasNext()) doSomethingElse(i2.next());   // copy-paste bug: uses i, compiles; c2 looks empty
// for limits scope: misuse is a compile error
for (Iterator<Element> i = c.iterator(); i.hasNext(); ) { ... }
for (int i = 0, n = expensiveComputation(); i < n; i++) { ... }   // n computed once, scoped
```
Exception: a variable initialized with an expression throwing a checked exception must be initialized in `try` (declare before it if needed after). Keep methods small: long methods put one task's variables in scope of another.
**Internals:** scope is a compiler concept; in bytecode a local is a slot (reused after scope end), so narrowing scope does not speed code; benefit is compile-time catching of misuse. JIT-compiled code keeps objects alive only while the variable is still used; do not null locals "to help GC". Lambdas need effectively final locals: late single assignment fits.
```java
BigDecimal total = null; String currency = null; ... // Bad: declared at top, forgot to assign currency -> null in DTO
var customer = customerRepo.findById(order.customerId()).orElseThrow();   // Good: declare with value at use
String label = switch (order.status()) { case PAID -> "Paid"; case PENDING -> "Pending"; case CANCELLED -> "Cancelled"; };   // assigned exactly once
```
**Java 10-21:** `var` (10) keeps initialized declarations short; `instanceof` patterns (16) scope the binding to the true branch; `switch` expressions (14) initialize finals; unnamed `_` (22): `catch (NumberFormatException _)`.

## Item 58: Prefer for-each loops to traditional for loops
**Rule:** Use `for (E e : elements)` for arrays and any `Iterable`.

**Why:** hides iterator/index so nothing to mistype; no performance cost.
```java
for (Iterator<Suit> i = suits.iterator(); i.hasNext(); )
    for (Iterator<Rank> j = ranks.iterator(); j.hasNext(); )
        deck.add(new Card(i.next(), j.next()));      // i.next() per card: NoSuchElementException
for (Suit suit : suits) for (Rank rank : ranks) deck.add(new Card(suit, rank));   // correct
```
Worse variant: when sizes divide evenly (two dice over the same 6-element collection) there is no exception, just 6 pairs instead of 36.
**Cannot use for-each:** removing elements while iterating (use iterator or `removeIf`), replacing elements (need index), parallel iteration of several collections. Make your own collections `Iterable`.
**Internals:** `javac` rewrites for-each: arrays to an index loop (length read once); `Iterable` to `iterator()`/`hasNext()`/`next()`. `ArrayList`/`HashMap` iterators are fail-fast (`modCount`); `list.remove(x)` inside for-each causes `ConcurrentModificationException` on the next `next()`. Escape analysis often removes the iterator allocation (not guaranteed).
```java
activeSessions.removeIf(s -> s.isExpired(now));              // best
for (var e : prices.entrySet()) report.add(e.getKey(), e.getValue());   // iterate maps via entrySet, not get()
```
**Pitfalls:** a session-cleanup job removing in for-each failed intermittently: removing the second-to-last element exits quietly, other positions throw. Test with expired sessions at various positions.
**Java 10-21:** `SequencedCollection.reversed()` (21) enables reverse for-each; record patterns (21) deconstruct inside the loop body.

## Item 59: Know and use the libraries
**Rule:** Standard library first, quality third-party (Guava) second, hand-written last.

```java
static Random rnd = new Random();
static int random(int n) { return Math.abs(rnd.nextInt()) % n; }   // three flaws
```
Flaws: short repeating cycle when `n` is a small power of 2; skewed distribution when `n` is not a power of 2 (for `n = 2 * (MAX_VALUE / 3)`, ~666,666 of a million land in the lower half); `Math.abs(Integer.MIN_VALUE)` is still negative so out-of-range results occur rarely.
```java
int r = ThreadLocalRandom.current().nextInt(n);   // ~3.6x faster than Random
in.transferTo(System.out);                        // Java 9 replaces copy loops
```
Benefits: expert knowledge, real-world testing, free speedups, new features, readable by others. Know `java.lang`, `java.util`, `java.io`, collections, streams, `java.util.concurrent`; read "what's new" per release. Since Java 7 do not use `Random`: `ThreadLocalRandom` for most cases, `SplittableRandom` for fork-join pools/parallel streams.
**Internals:** `int` two's complement range -2^31..2^31-1: negating `MIN_VALUE` overflows to itself, `%` keeps the dividend's sign (`Math.abs(MIN_VALUE) % 10` is `-8`). `nextInt()` has 2^32 values; `%` over a non-divisor biases small values (`Random.nextInt(bound)` rejects remainder samples). `Random` keeps its seed in an `AtomicLong` (CAS contention across threads); `ThreadLocalRandom` is per-thread. Neither is unpredictable: tokens, passwords, OTPs need `SecureRandom`.
```java
int shard = Math.floorMod(key.hashCode(), shardCount);          // not Math.abs(hashCode()) % n ("polygenelubricants".hashCode() == MIN_VALUE)
private static final SecureRandom SECURE = new SecureRandom();
byte[] bytes = new byte[32]; SECURE.nextBytes(bytes);
String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
```
**Pitfalls:** a partitioned cache threw `ArrayIndexOutOfBoundsException: Index -3` only for keys whose hash was `Integer.MIN_VALUE`; add a unit test with such a key.
**Java 10-21:** `RandomGenerator` and LXM algorithms (17, JEP 356: `RandomGenerator.of("L64X128MixRandom")`). Often re-implemented: `Math.floorMod`, `Math.addExact`, `Objects.requireNonNull`, `HttpClient` (11), `String.strip/repeat/lines` (11), `Stream.toList()` (16), `HexFormat` (17).

## Item 60: Avoid float and double if exact answers are required
**Rule:** For money and any exact computation use `BigDecimal`, `int`, or `long`.

**Why:** binary floating point cannot represent 0.1 exactly: `1.03 - 0.42 == 0.6100000000000001`, `1.00 - 9 * 0.10 == 0.09999999999999998`. Buying candy with `double` buys 3 and leaves `$0.3999999999999999`; with `BigDecimal` or cents it buys 4 and leaves 0.
```java
final BigDecimal TEN_CENTS = new BigDecimal(".10");   // String constructor, NEVER new BigDecimal(0.1)
BigDecimal funds = new BigDecimal("1.00");
for (BigDecimal price = TEN_CENTS; funds.compareTo(price) >= 0; price = price.add(TEN_CENTS)) { ... }
int funds = 100; for (int price = 10; funds >= price; price += 10) { funds -= price; itemsBought++; }   // cents
```
| Type | Pro | Con |
|---|---|---|
| `BigDecimal` | control over rounding (8 modes), when law dictates rounding | verbose, slow; compare with `compareTo`, not `equals`/`==` |
| `int` (<= 9 digits), `long` (<= 18 digits) | fast | manage the decimal point yourself |

**Internals:** `double` IEEE 754: 1 sign + 11 exponent + 52 mantissa bits (53 precision). 0.1 is a repeating binary fraction rounded at 53 bits (`0x3FB999999999999A`, exactly 0.1000000000000000055511151231257827021181583404541015625); `println(0.1)` prints the shortest string that round-trips. Every operation rounds and errors accumulate. `new BigDecimal(0.1)` keeps the wrong binary value; use `new BigDecimal("0.1")` or `BigDecimal.valueOf(0.1)` (via `Double.toString`). `BigDecimal` = unscaled `BigInteger` + `int` scale, so `new BigDecimal("2.0").equals(new BigDecimal("2.00"))` is false (`compareTo` is 0): risky as `HashMap` key.
Decision: not exact (measurement/science) -> `double`; exact with rounding rules or multi-currency -> `BigDecimal` + explicit `RoundingMode`; fixed smallest unit within 18 digits -> `long` minor units.
```java
public record Money(BigDecimal amount, Currency currency) {
    public Money {
        Objects.requireNonNull(currency);
        amount = amount.setScale(currency.getDefaultFractionDigits(), RoundingMode.HALF_EVEN);
    }
    public Money plus(Money o) { if (!currency.equals(o.currency)) throw new IllegalArgumentException(currency + " vs " + o.currency); return new Money(amount.add(o.amount), currency); }
    public long toMinorUnits() { return amount.movePointRight(currency.getDefaultFractionDigits()).longValueExact(); }
}
BigDecimal vat = total.multiply(new BigDecimal("0.10")).setScale(0, RoundingMode.HALF_UP);
if (paid.compareTo(total) == 0) markPaid();       // never paid == total on double
```
**Pitfalls:** end-of-day reconciliation off by a few units: fee service used `double`, accounting used `BigDecimal` + `HALF_EVEN` rounding at different steps: share one `Money` value object, DB `NUMERIC` or `BIGINT` minor units, specify the rounding step. Jackson parses decimal numbers into `double` for `Object`/`Map` fields: declare `BigDecimal` or enable `USE_BIG_DECIMAL_FOR_FLOATS`; DB column must be `NUMERIC`/`DECIMAL`, not `FLOAT`.

## Item 61: Prefer primitive types to boxed primitives
**Rule:** Use primitives when you have a choice; boxed only when required.

**Differences:** boxed values have identity distinct from value; can be `null`; primitives are faster/lighter.
```java
Comparator<Integer> naturalOrder = (i, j) -> (i < j) ? -1 : (i == j ? 0 : 1);
naturalOrder.compare(new Integer(42), new Integer(42));   // returns 1: == compares identity
static Integer i; if (i == 42) ...                        // NullPointerException (unboxing null)
Long sum = 0L; for (long k = 0; k < Integer.MAX_VALUE; k++) sum += k;   // boxes every iteration
// Fix: Comparator.naturalOrder() / Integer.compare(i, j); static int i; long sum
```
The broken comparator passes many tests (even sorting a million elements) because `<` auto-unboxes; only equal values fail. Minimal fix: unbox into two local `int`s first. Boxed is valid for collection elements/keys/values, type parameters (`ThreadLocal<Integer>`), and reflection.
**Internals:** autoboxing is `javac`: `Integer.valueOf(5)` / `x.intValue()`. `valueOf` caches -128..127 (tunable `-XX:AutoBoxCacheMax`); `Short`, `Byte`, `Character` (0..127), `Long` also; `Double`/`Float` do not. `==` on small values "works" (same cached object), fails from 128 (`Integer c = 128, d = 128; c == d` false, `c.equals(d)` true). Mixed `Integer`/`int` always unboxes; unboxing `null` calls `intValue()` on null. A boxed `Integer` is ~16 bytes + 4-byte ref, so `List<Integer>` of a million is far heavier than `int[]` and cache-unfriendly.
```java
Objects.equals(order.getOwnerId(), user.getId());      // not == on two Long
int stock = stockByProduct.getOrDefault(productId, 0);  // not get() on Map<Long,Integer> (NPE)
counters.merge(k, 1L, Long::sum);
public record OrderId(long value) {}  public record UserId(long value) {}    // typed IDs, no == trap
long total = orders.stream().mapToLong(Order::amountMinor).sum();           // LongStream, no boxing
LongAdder hits = new LongAdder();
```
**Pitfalls:** an ownership check `order.getOwnerId() == user.getId()` (two `Long`) passed tests with ids < 128 and returned 403 in production (Error Prone `BoxedPrimitiveEquality`; use test ids > 127). Mixed ternary `Integer x = flag ? map.get(k) : 0;` unboxes `map.get(k)` to `int` and throws NPE on null. `new Integer(...)` deprecated in 9, for removal in 16.
**Java 10-21:** Valhalla value classes not yet released; the rule stands through 21/25. A record wrapping a `long` gives typed ids.

## Item 62: Avoid strings where other types are more appropriate
**Rule:** `String` is for text. Give structured data its own type.

| `String` is a poor substitute for | Use |
|---|---|
| numeric values, yes/no | `int`, `BigInteger`, `boolean`, `enum` |
| enumerated values | enum (Item 34) |
| aggregates `className + "#" + id` | class or record (delimiter collisions, slow parse, no `equals`/`compareTo`) |
| capabilities (global namespace keys) | unforgeable key object; evolves into `ThreadLocal<T>` |

```java
record Key(String className, long id) {}   record UserId(long value) {}
```
Capability example: an old thread-local design keyed by `String`: two clients choosing the same name share a variable; a malicious client picks a clashing name to read others' data. Fix: an unforgeable key object; then drop the key: `ThreadLocal<T>` itself is the key (`get`/`set`, type-safe).
```java
// Bad: transfer("VND", "ACC-1", "ACC-2", "100000") swapped args compile; tenantId + ":" + userId collides ("a:b"+"c" vs "a"+"b:c"); "ACTVE" typo unnoticed
public record CacheKey(String tenantId, String userId) {}
public void transfer(AccountNo from, AccountNo to, Money amount) { ... }
public record Email(String value) {       // validate once at the boundary
    private static final Pattern P = Pattern.compile("^[^@\\s]+@[^@\\s]+$");
    public Email { if (value == null || !P.matcher(value).matches()) throw new IllegalArgumentException("invalid email"); value = value.toLowerCase(Locale.ROOT); }
}
```
**Pitfalls:** two tenants saw each other's cached data after a new tenant id contained `:`. Convert controller `String` inputs to typed values immediately at the boundary.
**Java 10-21:** records make tiny types one-liners; sealed interfaces describe structurally different value sets, stronger than enums when variants carry data.

## Item 63: Beware the performance of string concatenation
**Rule:** Do not use `+` to build a string in a loop. Use `StringBuilder`.

**Why:** `String` is immutable; each `result += x` copies the whole string so n appends cost O(n^2).
```java
String result = ""; for (int i = 0; i < numItems(); i++) result += lineForItem(i);   // quadratic
StringBuilder b = new StringBuilder(numItems() * LINE_WIDTH);                          // linear
for (int i = 0; i < numItems(); i++) b.append(lineForItem(i));
return b.toString();
```
100 lines x 80 chars: pre-sized `StringBuilder` 6.5x faster, not pre-sized 5.5x, gap grows with n. `+` for one output line or a small `toString` is fine. Also: char arrays, or process strings one at a time.
**Internals:** to Java 8, `a + b + c` -> `new StringBuilder().append(...)...toString()` (per-iteration new builder, double copy). Java 9 (JEP 280): `invokedynamic` -> `StringConcatFactory.makeConcatWithConstants`, one exactly sized allocation per expression; still quadratic in a loop. Compact Strings (9, JEP 254): Latin-1 strings use 1 byte/char, Vietnamese with diacritics use UTF-16 (2 bytes); `StringBuilder` does the same. Default capacity 16, doubles when full (amortized linear).
```java
log.debug("payload={}", request);      // placeholder: formatted only if enabled; not "payload=" + toJson(request)
public void exportCsv(Stream<OrderDto> orders, Writer out) throws IOException {   // best: stream, constant memory
    try (var w = new BufferedWriter(out)) { w.write("id,customer,amount\n"); for (var o : (Iterable<OrderDto>) orders::iterator) { w.write(...); w.newLine(); } }
}
String ids = orderIds.stream().map(String::valueOf).collect(Collectors.joining(",", "[", "]"));
```
**Pitfalls:** an export API took 2 s for 5k rows but timed out at 100k with GC pauses (`csv += line`): use `StringBuilder`, then stream to the response.
**Java 10-21:** single-expression `+` is efficient since 9 via `invokedynamic`; use `String.join`, `Collectors.joining`, text blocks (15), `String.formatted` (15). String Templates were preview in 21/22 and withdrawn (not in Java 23).

## Item 64: Refer to objects by their interfaces
**Rule:** If an appropriate interface exists, use it for parameters, return values, variables, and fields. Name the class only when creating the object.
```java
LinkedHashSet<Son> sonSet = new LinkedHashSet<>();   // bad
Set<Son> sonSet = new LinkedHashSet<>();             // good: switching to HashSet changes one word
```
Reasons to switch implementations: performance (`HashMap` -> `EnumMap`) or functionality (`LinkedHashMap` ordering). Beware code silently relying on `LinkedHashSet` order. Use class types for value classes (`String`, `BigInteger`), class-based frameworks (`OutputStream`), or when you need class-specific methods; with no interface, use the least specific class.
**Internals:** `invokeinterface` vs `invokevirtual`: HotSpot profiles actual types per call site; monomorphic/bimorphic sites are inlined with a cheap type check; only megamorphic sites need table lookups (cost comes from many implementations, not the declared type). Declared interface types have no meaningful performance cost.
```java
public Map<String, List<ReportRow>> groupByRegion(Collection<ReportRow> rows) { ... }   // not ArrayList/HashMap in signatures
public SequencedMap<Region, List<ReportRow>> groupByRegion(Collection<? extends ReportRow> rows) { ... }   // result states the contract
public interface OrderRepository { Optional<Order> findById(OrderId id); void save(Order o); }   // JDBC and in-memory test impls
```
**Java 10-21:** `SequencedCollection`/`SequencedMap` (21) commit to order without naming `LinkedHashSet`. `var` infers the implementation type, not the interface: acceptable for short local scopes; fields, parameters, returns still use interfaces.

## Item 65: Prefer interfaces to reflection
**Rule:** If you must use a class unknown at compile time, use reflection only to instantiate it, then call through an interface or superclass.

**Cost of reflection:** lose compile-time type and exception checking; verbose; slow (a no-arg `int` method ~11x slower).
```java
Class<? extends Set<String>> cl = (Class<? extends Set<String>>) Class.forName(args[0]);   // unchecked
Set<String> s = cl.getDeclaredConstructor().newInstance();                                  // reflection only here
s.addAll(Arrays.asList(args).subList(1, args.length));                                      // normal interface calls
```
Even so: six checked exceptions (catch `ReflectiveOperationException`) and ~25 lines for what a constructor does in one. The book's example prints duplicates-removed arguments (`HashSet` random order, `TreeSet` alphabetical). Rare valid use: support several library versions (compile against oldest, reach newer features reflectively with fallback).
**Internals:** `Class.forName` loads the class and runs static initializers (typos surface at runtime as `ClassNotFoundException`). `Method.invoke` checks access, boxes args into `Object[]`, unboxes the result, wraps any target exception in `InvocationTargetException`. Before JDK 18 native accessors for ~15 calls then generated bytecode ("inflation"); from JDK 18 (JEP 416) reflection is rebuilt on `MethodHandle`. `MethodHandle`s are type-checked once; in a `static final` field JIT can inline them. `setAccessible(true)` on JDK internals is blocked by default since 16/17 (JEP 396/403), need `--add-opens`.
```java
ExportPlugin load(String className) {       // good: reflection only to instantiate, then interface
    try { return Class.forName(className).asSubclass(ExportPlugin.class).getDeclaredConstructor().newInstance(); }
    catch (ReflectiveOperationException e) { throw new PluginLoadException(className, e); }
}
// Best: ServiceLoader (module-info: uses/provides), no class-name strings
Map<String, ExportPlugin> plugins = ServiceLoader.load(ExportPlugin.class).stream().map(ServiceLoader.Provider::get).collect(Collectors.toMap(ExportPlugin::format, p -> p));
OrderDto toDto(ResultSet rs) throws SQLException { return new OrderDto(rs.getLong("id"), rs.getString("customer")); }   // hand-written or build-time generated (MapStruct) mapper
```
**Pitfalls:** a reflection mapper matching columns by field name silently skipped a renamed field (`customerName` -> `customer`): empty customer names and no failing tests. Fetching `getDeclaredFields()` per row per call is slow.
**Java 10-21:** `ServiceLoader` with `provides`/`uses`; `MethodHandle`/`VarHandle` are faster; module system (17) blocks `setAccessible` on JDK internals; Micronaut, Quarkus, Spring AOT move reflection to build time (GraalVM native image needs reflection declared up front).

## Item 66: Use native methods judiciously
**Rule:** Think hard before using JNI. If required, use as little native code as possible and test thoroughly.

**Why not:** historical reasons were platform features, existing native libraries, and speed; the last rarely holds now (`BigInteger` was rewritten from C to Java and got faster). Costs: memory unsafety (a native bug crashes the whole JVM, `hs_err_pid*.log`, no Java exception), poor portability, hard debugging, GC does not track native memory, JNI crossing overhead (JIT cannot inline across it), verbose glue code.
**Internals:** each call switches thread state Java -> native -> Java; Java objects are passed by handle so GC can move them; direct array access needs copy or pinning (hurts GC). `malloc` memory is off-heap: absent from heap dumps, not collected, not limited by `-Xmx`; leaks show only as growing RSS (container OOM-kill; diagnose with `-XX:NativeMemoryTracking=summary`).
```java
CRC32C crc = new CRC32C(); crc.update(data);               // Java 9, JIT uses CPU instructions
MessageDigest sha = MessageDigest.getInstance("SHA-256");
// Must call a C library: FFM API (Java 22), no C glue
Linker linker = Linker.nativeLinker();
MethodHandle strlen = linker.downcallHandle(linker.defaultLookup().find("strlen").orElseThrow(), FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS));
try (Arena arena = Arena.ofConfined()) { MemorySegment s = arena.allocateFrom("Hello"); long len = (long) strlen.invokeExact(s); }
```
**Pitfalls:** pods OOM-killed every few days with half the `-Xmx` heap used: an image-compression JNI library leaked native memory on an error branch; fix by switching to pure Java and sizing container memory for off-heap use.
**Java 10-21:** FFM API (final in Java 22) is the safer replacement, `jextract` generates bindings from C headers; Java 24 warns when using JNI without `--enable-native-access` (JEP 472, "integrity by default").

## Item 67: Optimize judiciously
**Rule:** Strive to write good programs rather than fast ones. Design with performance in mind, then measure and optimize only what the profiler shows.

Maxims: Wulf (more computing sins are committed in the name of efficiency than for any other reason); Knuth (premature optimization is the root of all evil, ~97% of the time); Jackson (Rule 1: don't; Rule 2, experts only: don't yet).
- Well-hidden information (Item 15) lets slow parts be optimized later without affecting others.
- Hardest to change later: APIs, wire protocols, persistent data formats: consider performance when designing them (`Component.getSize()` returns a mutable `Dimension`, forcing allocation per call, never fixable).
- Do not warp an API for speed: the performance problem may vanish, the warped API stays.
- Measure before and after every change; programs spend 90% of time in 10% of code; a quadratic algorithm cannot be tuned, only replaced. Java's performance model is harder to predict than C's and varies by JVM, version, hardware.
**Internals:** interpreter + profiling -> C1 -> C2 (tiered): inlining, escape analysis, bounds-check elimination, loop unrolling; assumptions that turn out wrong cause deoptimization. Hand-rolled `System.nanoTime()` microbenchmarks mislead (no warm-up, dead-code elimination, constant folding): use JMH (`Blackhole`, forks, warm-up).
```java
// Measure first (JFR on a production-like environment): java -XX:StartFlightRecording=duration=120s,filename=app.jfr -jar app.jar
// 70% in N+1 queries -> fix the query, not the Java loop
@State(Scope.Benchmark) @Warmup(iterations = 5) @Measurement(iterations = 10) @Fork(2)
public class PriceCalcBench { @Benchmark public void current(Blackhole bh) { bh.consume(PriceCalc.total(lines)); } }
Cache<Long, CustomerDto> cache = Caffeine.newBuilder().maximumSize(10_000).expireAfterWrite(Duration.ofMinutes(5)).recordStats().build();   // bounded, only if profiler says so
```
**Pitfalls:** two sprints rewriting JSON serialization "for speed" changed nothing; JFR later showed waiting on an undersized DB connection pool.
**Java 10-21:** JFR and async-profiler for production, JMH for microbenchmarks; GC folklore dates fast (G1 default from 9; generational ZGC from 21, default ZGC mode in 23, non-generational removed in 24); virtual threads (21) make blocking I/O a reasonable choice again.

## Item 68: Adhere to generally accepted naming conventions
**Rule:** Typographical conventions are followed almost without exception; grammatical ones are looser.

| Kind | Convention | Example |
|---|---|---|
| Package, module | lowercase, reversed domain, short components | `com.google.common.collect` |
| Class, interface, enum, annotation | UpperCamelCase, acronyms like words | `HttpUrl` (not `HTTPURL`) |
| Method, field | lowerCamelCase | `groupingBy`, `getCrc` |
| Constant (`static final`, immutable) | UPPER_SNAKE_CASE | `MIN_VALUE` |
| Local variable | like members, abbreviations OK | `i`, `denom` |
| Type parameter | one letter | `T`, `E`, `K`/`V`, `X` (exception), `R` |

| Grammar | Example |
|---|---|
| instantiable class: singular noun; utility class: often plural | `Thread`, `Collectors` |
| interface: like classes, or adjective `-able`/`-ible` | `Runnable`, `Iterable` |
| action method: verb | `append`, `drawImage` |
| boolean method: `is`/`has` | `isEmpty`, `hasSiblings` |
| attribute: noun or `get` | `size()`, `getTime()` |
| conversion: `toX` (new object), `asX` (view), `xValue` (primitive) | `toArray`, `asList`, `intValue` |
| static factory | `from`, `of`, `valueOf`, `getInstance`, `newInstance`, `getType`, `newType` (Item 1) |

A constant is a `static final` field with an immutable value: a mutable `static final List` is not a constant, so lowerCamelCase. Avoid package names starting with `java`/`javax`. Naming conventions have no JVM-level internals: they exist for readers.
```java
public class order_service { static final List<String> Cache = ...; public boolean Validate(OrderDTO DTO) ...; public HTTPURLConnection openHTTPURL() ...; }   // Bad
public record OrderSummary(OrderId id, Money total) {}                 // accessors id(), total(): no get
public sealed interface PaymentResult permits Approved, Declined {}    // not "PaymentResultImpl"
Money.of(amount, currency); order.toDto(); list.asUnmodifiable();      // of / to / as with correct meaning
```
**Java 10-21:** record accessors use the component name (`point.x()`), no `get`; JavaBeans and some older Jackson versions expect `getX()`: check framework support before turning DTOs into records. Unnamed `_` (22) is the standard name for a required-but-unused variable.

## Solution Architect takeaways: Chapter 9
- **Conventions:** money always through one shared `Money` value object (`BigDecimal` + `Currency`, or `long` minor units), never `double`/`float` for money in DTOs, entities, DB columns, Kafka messages, JSON; document rounding mode and rounding step (per line vs per invoice total) in domain docs; ids have own types (`record OrderId(long value)`), objects compared with `equals`, never `==` on boxed types; external data (JSON, headers, query params) converted to structured types at the controller/adapter; cache/message/routing keys are records or explicitly encoded, never delimiter-joined strings; public parameters and returns use interfaces, implementation types only at `new`/factory; no reflection in business code (plugins via `ServiceLoader`/DI, mapping hand-written or build-time generated); no new JNI (use FFM 22+ isolated in an adapter module); every optimization proposal carries before/after numbers (JFR, async-profiler, JMH); API, DB schema, message format get performance review up front (payload size, pagination, round trips); string concatenation in loops or unbounded data uses `StringBuilder`, `Collectors.joining`, or stream writing; logs use `{}` placeholders; standard Java naming (acronyms as words), Checkstyle in CI.
- **Trade-offs:** `BigDecimal` (rounding rules, multi-currency, division; slower, `equals` scale trap) vs `long` minor units (one currency, no fractions; manage decimal point, use `Math.addExact`) vs `double` (measurement, statistics, ML only); primitive (fields, locals, math) vs boxed (collections, generics, "absent" value); typed record vs `String`; reflection (instantiate plugin once) vs `ServiceLoader` (standard plugins) vs `MethodHandle` (hot dynamic calls) vs build-time code generation (mappers, serializers); `+` (one expression) vs `StringBuilder` (loops) vs `joining` (streams) vs stream writing (unbounded data); pure Java first, FFM only to call an existing C library, JNI only on old JDKs.
- **ADR candidates:** (1) shared library with `record Money(BigDecimal amount, Currency currency)`, rounding by `currency.getDefaultFractionDigits()` and `HALF_EVEN` unless the domain says otherwise, wire format as decimal string or minor-unit integer + ISO 4217 code, DB `NUMERIC(19,4)` or `BIGINT`, ban `double` for money via static analysis and ArchUnit; parallel-run migration. (2) Business code does not use `java.lang.reflect`: hand-written or generated mapping, `ServiceLoader`/DI for plugins, exceptions confined to infrastructure modules with separate review (frameworks still use reflection internally).
- **Review checklist:** no `double`/`float` for money or exact counts, no `FLOAT` money columns; no `new BigDecimal(double)`; `BigDecimal` compared via `compareTo`, every division has `RoundingMode`/`MathContext`; no `==`/`!=` on boxed types; no unboxing of possibly-null values (`map.get`, entity `Integer`, mixed ternary); no boxed accumulators in loops; no `Math.abs(x) % n` (use `Math.floorMod`); `SecureRandom` for tokens/passwords/OTP, no shared `Random` across threads; no `+=` string loops; no delimiter-joined keys; interface-typed declarations; no `setAccessible(true)`/`Class.forName`/`Method.invoke` in business code; no removal inside for-each; variables declared at first use with value; performance changes come with measurements.
- **Detection:** Error Prone `BoxedPrimitiveEquality`, `ReferenceEquality`; SpotBugs `DM_NUMBER_CTOR`, `DMI_BIGDECIMAL_CONSTRUCTED_FROM_DOUBLE`, `RV_ABSOLUTE_VALUE_OF_RANDOM_INT`, `RV_ABSOLUTE_VALUE_OF_HASHCODE`, `SBSC_USE_STRINGBUFFER_CONCATENATION`; PMD `UseStringBufferForStringAppends`, `LooseCoupling`; Checkstyle `TypeName`, `MethodName`, `ConstantName`, `AbbreviationAsWordInName`; ArchUnit rules for `double` money fields and `java.lang.reflect` in domain packages; Sonar/IntelliJ for collection modification while iterating.
