# Lambdas and Streams (Items 42-48)

Lambdas replace anonymous classes for small behavior. Streams excel at transform/filter/group, but not every loop should become a stream and parallel streams are often not faster.

## Item 42: Prefer lambdas to anonymous classes
**Rule:** Use lambdas for small function objects; anonymous classes only for types that are not functional interfaces.
```java
Collections.sort(words, (s1, s2) -> Integer.compare(s1.length(), s2.length()));
words.sort(comparingInt(String::length));
```
- Parameter types are inferred (omit unless clearer); inference relies on generics, so raw types break lambdas.
- Lambdas have no name or docs: ideally 1 line, max 3; longer -> named method.
- Enums can take lambdas via constructor (`PLUS("+", (x, y) -> x + y)` with `DoubleBinaryOperator` field) instead of constant-specific bodies; the lambda cannot access instance members.
- Still use anonymous classes for: abstract classes, interfaces with several abstract methods, code needing a reference to itself (in a lambda `this` is the enclosing instance; in an anonymous class it is the anonymous instance). Do not serialize lambdas/anonymous classes (use a private static nested class for a serializable `Comparator`).

**Internals:** anonymous class = a real class file (`WordSorter$1`), new object per evaluation, holds `this$0` in instance methods. Lambda = private synthetic method (`lambda$main$0`, static if no `this`) + `invokedynamic` -> `LambdaMetafactory` generates a small class at runtime (hidden class since Java 15). Non-capturing lambda: same instance every time (nearly free). Capturing lambda: a new object per evaluation (escape analysis may remove it, not guaranteed). Serialized lambdas depend on synthetic names that change when another lambda is added.
```java
public record Order(long id, Instant createdAt, BigDecimal total) {
    public static final Comparator<Order> RECENT_FIRST =       // captures nothing: one shared instance
        Comparator.comparing(Order::createdAt).reversed().thenComparingLong(Order::id);
}
cache.stream().sorted(Order.RECENT_FIRST).toList();
```
**Pitfalls:** a global event bus held `ReportScreen` objects alive via anonymous-class `this$0`; switching to a lambda does not fix it if the lambda still uses screen fields. Fix: unregister on close (return an `AutoCloseable` handle from `subscribe`). Non-capturing lambdas are singletons: never rely on `==`/`equals` of lambdas (no identity guarantee); keep the handle to unsubscribe instead of re-passing the lambda.
**Java 10-21:** hidden classes (15, JEP 371); unnamed `_` (22, JEP 456): `map.forEach((_, v) -> total += ...)`; records pair naturally with `Comparator.comparing(Order::createdAt)`.

## Item 43: Prefer method references to lambdas
**Rule:** Use a method reference when shorter and clearer; otherwise keep the lambda.
```java
map.merge(key, 1, (count, incr) -> count + incr);   // parameter names are noise
map.merge(key, 1, Integer::sum);
```
| Kind | Example | Lambda equivalent |
|---|---|---|
| Static | `Integer::parseInt` | `str -> Integer.parseInt(str)` |
| Bound (receiver fixed at creation) | `Instant.now()::isAfter` | `Instant then = Instant.now(); t -> then.isAfter(t)` |
| Unbound (receiver is first arg) | `String::toLowerCase` | `str -> str.toLowerCase()` |
| Class constructor | `TreeMap<K,V>::new` | `() -> new TreeMap<K,V>()` |
| Array constructor | `int[]::new` | `len -> new int[len]` |

Lambda is better when the method is in the same class with a long name (`() -> action()`), and `x -> x` over `Function.identity()`. Method references are an escape hatch: extract a long lambda to a named method and reference it.
**Internals:** also `invokedynamic`/`LambdaMetafactory`, usually without a synthetic method (metafactory takes a method handle). A bound reference evaluates its receiver once at creation (`Instant.now()::isAfter` calls `now()` once; the lambda calls it every time); a `null` receiver throws `NullPointerException` at creation, the lambda only when invoked.
```java
.filter(Customer::isActive).filter(not(this::isBlockedByCompliance)).map(CustomerMapper::toDto).toList();
```
**Pitfalls:** references to overloaded methods can make overload resolution ambiguous: `exec.submit(System.out::println)` does not compile (`println` overloads, `submit` takes `Runnable` and `Callable`, Item 52).
**Java 10-21:** `Predicate.not(String::isBlank)` (11).

## Item 44: Favor the use of standard functional interfaces
**Rule:** Use `java.util.function` unless you have a real reason; always annotate custom ones `@FunctionalInterface`.

**Why:** 43 ready-made shapes compose with every library and readers learn no new names. Remember six basics, derive the rest:

| Interface | Signature | Example |
|---|---|---|
| `UnaryOperator<T>` | `T apply(T t)` | `String::toLowerCase` |
| `BinaryOperator<T>` | `T apply(T t1, T t2)` | `BigInteger::add` |
| `Predicate<T>` | `boolean test(T t)` | `Collection::isEmpty` |
| `Function<T,R>` | `R apply(T t)` | `Arrays::asList` |
| `Supplier<T>` | `T get()` | `Instant::now` |
| `Consumer<T>` | `void accept(T t)` | `System.out::println` |

Each has three primitive variants (`IntPredicate`, `LongBinaryOperator`...), conversion variants (`LongToIntFunction`), two-argument variants (`BiPredicate`, `BiFunction`, `BiConsumer`, `ToIntBiFunction`, `ObjIntConsumer`), and `BooleanSupplier`. Do not use boxed basics (`Function<Integer,Integer>`) for bulk work (Item 61): erased to `Object apply(Object)`, each call boxes (`Integer.valueOf` caches only -128..127).
Write your own when none fits (three parameters, checked exception), or the interface is widely used and benefits from a descriptive name, strong contract, or its own defaults (`Comparator` is structurally `ToIntBiFunction<T,T>`). `@FunctionalInterface` documents intent and makes a second abstract method a compile error.
```java
@FunctionalInterface
public interface IoFunction<T, R> {
    R apply(T t) throws IOException;
    static <T, R> Function<T, R> unchecked(IoFunction<T, R> f) {
        return t -> { try { return f.apply(t); } catch (IOException e) { throw new UncheckedIOException(e); } };
    }
}
List<String> contents = paths.stream().map(IoFunction.unchecked(Files::readString)).toList();
```
**Pitfalls:** do not overload methods taking different functional interfaces in the same parameter position (`ExecutorService.submit(Callable)` vs `submit(Runnable)` sometimes needs casts, Item 52). A custom interface that is just a renamed `Function` blocks composition (`andThen`, `compose`) for no gain; one with domain meaning/contract (`RetryPolicy` stateless) earns its place.
**Java 10-21:** `Predicate.not` (11); the 43 interfaces unchanged through Java 25. A lambda cannot implement a sealed interface: use sealed interface + records for "one of a few fixed behaviors", functional interfaces for free-form behavior.

## Item 45: Use streams judiciously
**Rule:** Combine streams and loops, each where it fits best. When unsure, write both and keep the more readable one.

Pipeline = source + intermediate operations + one terminal operation; lazy: without a terminal operation nothing runs.
**Internals:** each intermediate op adds a stage; at the terminal op stages are fused into nested `Sink`s and elements are pulled one at a time from the source `Spliterator` (no intermediate lists). Short-circuiting ops (`limit`, `findFirst`, `anyMatch`) stop pulling (infinite `Stream.iterate` can finish); stateful ops (`sorted`, `distinct`) buffer. A stream is single-use: second terminal op throws `IllegalStateException: stream has already been operated upon or closed`.
```java
// Overuse: unreadable chars/StringBuilder pipeline inside groupingBy
// Balanced: named helper
words.collect(groupingBy(word -> alphabetize(word))).values().stream()
     .filter(group -> group.size() >= minGroupSize).forEach(g -> System.out.println(g.size() + ": " + g));
```
**Streams fit:** uniform transformation, filtering, combining (reduce), collecting into collections, searching for a match.
**Loops fit:** mutating locals, `return`/`break`/`continue`, checked exceptions, needing values from multiple earlier stages. Streams struggle to re-access a prior stage's value after mapping, and with accumulating several variables (use a record as pair, e.g. `record Candidate(BigInteger p, BigInteger mersenne) {}`). The Cartesian product of a deck: nested loops or `flatMap`, choose by team preference.
```java
for (Invoice inv : invoices.findPendingSync()) {      // checked exception + early return: loop
    SyncResult r = erpClient.push(inv);
    if (r.isFatal()) return Optional.of(inv);
}
```
**Pitfalls:** `"Hello world!".chars().forEach(System.out::print)` prints ints (`chars()` returns `IntStream`): cast to `(char)` or avoid streams for chars. Name lambda parameters carefully (no explicit types); name stream-returning methods plural (`primes()`). Stack traces are long (`ReferencePipeline`...): extract named methods instead of `lambda$overdue$3`. Do not use `peek` for business logic (may be skipped, e.g. `count()` on a sized source since Java 9).
**Java 10-21:** `takeWhile`, `dropWhile`, `Stream.iterate(seed, hasNext, next)` (9); `Stream.toList()`, `mapMulti` (16); Stream Gatherers (JEP 485, final in 24, e.g. `Gatherers.windowSliding`).

## Item 46: Prefer side-effect-free functions in streams
**Rule:** Every function passed into a pipeline should be pure. Use `forEach` only to report results, not to compute. Learn the collectors.

```java
// Bad: loop in stream clothing (unsafe if parallel)
Map<String, Long> freq = new HashMap<>();
words.forEach(word -> freq.merge(word.toLowerCase(), 1L, Long::sum));
// Good
Map<String, Long> freq = words.collect(groupingBy(String::toLowerCase, counting()));
List<String> topTen = freq.keySet().stream().sorted(comparing(freq::get).reversed()).limit(10).collect(toList());
```
Explicit duplicate-key and result-type policies:
```java
Map<Region, BigDecimal> revenueByRegion = orders.stream().collect(groupingBy(Order::region, () -> new EnumMap<>(Region.class), reducing(BigDecimal.ZERO, Order::total, BigDecimal::add)));
Map<Long, CustomerDto> byId = customers.stream().collect(toMap(CustomerDto::id, identity(), BinaryOperator.maxBy(comparing(CustomerDto::updatedAt))));
Stats s = orders.stream().collect(teeing(counting(), reducing(BigDecimal.ZERO, Order::total, BigDecimal::add), Stats::new));   // Java 12
```
**Internals:** a `Collector` has supplier, accumulator, combiner, finisher. Sequential: one container. Parallel: one container per chunk, no sharing, merged by the combiner (no locks needed). `forEach` into an outer `HashMap` in parallel loses updates/corrupts it. Two-arg `toMap` throws `IllegalStateException` on duplicate keys (message includes the values since Java 9) and `NullPointerException` on `null` values (it uses `HashMap.merge`).

| Collector | Use |
|---|---|
| `toList()`, `toSet()`, `toCollection(TreeSet::new)` | collect into a collection |
| `toMap(keyFn, valueFn)` | throws on duplicate key |
| `toMap(keyFn, valueFn, mergeFn)` | handle duplicates (`maxBy(comparing(Album::sales))`, `(v1, v2) -> v2`) |
| `toMap(..., mergeFn, TreeMap::new)` | choose the map type |
| `groupingBy(classifier [, mapFactory], downstream)` | grouping (factory comes before downstream) |
| `partitioningBy(predicate)` | `Boolean`-keyed map |
| `counting()`, `summingInt`, `mapping`, `filtering`, `collectingAndThen` | downstream only (do not write `collect(counting())`, use `count()`) |
| `joining(", ", "[", "]")` | join strings |

`groupingByConcurrent` returns a `ConcurrentHashMap` (parallel, order not needed).
**Pitfalls:** nightly reconciliation was off by hundreds due to `parallelStream().forEach(tx -> totals.merge(...))` on a `HashMap`; fix with `collect(groupingBy(..., reducing(...)))`. `groupingBy` returns `HashMap` and `toSet()` a `HashSet` by contract-less default: pass a factory (`TreeMap::new`, `LinkedHashMap::new`) if order or mutability matters.
**Java 10-21:** `Stream.toList()` (16) is unmodifiable and allows `null` elements; `toUnmodifiableList/Set/Map` (10) throw `NullPointerException` on `null`; `teeing` (12).

## Item 47: Prefer Collection to Stream as a return type
**Rule:** Public APIs should return `Collection` (or a subtype) when possible: it serves both loops and streams.

**Why:** `Stream` does not extend `Iterable`, so `for (ProcessHandle ph : ProcessHandle.allProcesses()::iterator)` does not compile; returning `Iterable` hurts stream users. Adapters (not in the JDK):
```java
public static <E> Iterable<E> iterableOf(Stream<E> stream) { return stream::iterator; }
public static <E> Stream<E> streamOf(Iterable<E> it) { return StreamSupport.stream(it.spliterator(), false); }
```
- Small sequences: `ArrayList`, `HashSet`. Large sequences with a compact description: custom collection over `AbstractList` (`PowerSet.of`: `size()` is `1 << n`, `get(i)` builds a subset from bits of `i`; `size()` is `int` so max 30 source elements). Unknown size: `Stream` or `Iterable`.
- Book numbers: stream-to-`Iterable` adapter 2.3x slower loop; custom collection ~1.4x faster than the stream version. All contiguous sublists of a list grow quadratically: the book returns a stream (prefixes then suffixes via `flatMap`).
**Internals:** `for (X x : expr)` needs `Iterable`; `stream::iterator` has no target type (cast makes it compile, messy). A stream keeps "consumed" state: caching/returning one stream to two callers throws `IllegalStateException`. Streams can hold resources (`Files.lines`, DB cursors), are `AutoCloseable`: returning one hands the closing duty to callers who forget.
```java
public interface OrderRepository {
    List<Order> findByCustomer(long customerId);                              // immutable list; empty if none
    void forEachSince(Instant since, Consumer<? super Order> action);        // repo opens and closes the cursor itself
}
public void forEachSince(Instant since, Consumer<? super Order> action) {
    try (Stream<Order> s = jdbc.queryForStream(SQL_SINCE, mapper, since)) { s.forEach(action); }
}
```
**Pitfalls:** repository returning `Stream<Order>` from a JDBC cursor; callers used `findFirst()` without closing: "Connection is not available, request timed out". Return type is a long-term contract: `List` to streaming later is hard; for unbounded data design pagination or callbacks from the start.
**Java 10-21:** `List.copyOf` (10), `Stream.toList()` (16); `SequencedCollection` (21) adds `getFirst()`, `getLast()`, `reversed()` to `List`, `Deque`, `LinkedHashSet`: return it when order is part of the contract.

## Item 48: Use caution when making streams parallel
**Rule:** Do not parallelize unless you have strong reason it is correct and faster. Measure in realistic conditions.

**Why:** `.parallel()` runs chunks on the JVM-wide common `ForkJoinPool` and only pays off when the source splits evenly, per-element work is CPU-heavy, and merging is cheap. Book example: adding `.parallel()` to the Mersenne-primes pipeline (`Stream.iterate` source + `limit`) printed nothing at 90% CPU for 30+ minutes (liveness failure); wrong results from non-associative functions or side effects are safety failures.

**Internals:** `.parallel()` sets one flag for the whole pipeline (last `parallel()`/`sequential()` call wins). Terminal op creates a `ForkJoinTask` that recursively calls `Spliterator.trySplit()`. `ArrayList`, arrays, `IntStream.range` (SIZED/SUBSIZED) split nearly free; `HashMap`/`HashSet` split by bucket; `Stream.iterate`/`LinkedList` split by sequential batch copying (benefit swallowed). Common pool: CPUs-1 workers plus the calling thread, work stealing. Merging via `collect` copies data and can cost more than the compute; ordered pipelines with `limit`/`findFirst` must wait and preserve order (use `unordered()`/`findAny` if not needed).

| Factor | Good for parallel | Bad for parallel |
|---|---|---|
| Source | `ArrayList`, `HashMap`, `HashSet`, `ConcurrentHashMap`, arrays, `IntStream.range`, `LongStream.range` | `Stream.iterate`, `limit`, `LinkedList` |
| Locality | primitive arrays (contiguous) | reference arrays to scattered objects |
| Terminal op | `reduce`, `min`, `max`, `count`, `sum`, `anyMatch` | `collect` (expensive merging) |

- Rule of thumb: elements x lines of code per element >= 100,000.
- `reduce` functions must be associative, non-interfering, stateless; parallel `forEach` loses order (`forEachOrdered`). Random numbers: `SplittableRandom` (`Random` is synchronized).
```java
static long pi(long n) { return LongStream.rangeClosed(2, n).parallel().mapToObj(BigInteger::valueOf).filter(i -> i.isProbablePrime(50)).count(); }
// pi(10^8): 31 s -> 9.2 s on 4 cores. For blocking I/O (Java 21+): virtual threads, submit all before waiting
try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
    List<Future<PriceDto>> futures = skus.stream().map(sku -> exec.submit(() -> pricingClient.fetch(sku))).toList();
    for (Future<PriceDto> f : futures) { try { result.add(f.get(2, TimeUnit.SECONDS)); } catch (ExecutionException | TimeoutException e) { result.add(PriceDto.unavailable()); } }
}
```
**Pitfalls:** `parallelStream()` doing blocking HTTP in a controller took the whole common pool: p99 80 ms -> 20 s at 15% CPU; unrelated `CompletableFuture.supplyAsync` without an executor shares the same pool. Running a parallel stream inside `myForkJoinPool.submit(...)` is an implementation detail, not guaranteed. `-Djava.util.concurrent.ForkJoinPool.common.parallelism` affects the whole JVM.
**Java 10-21:** for blocking I/O use virtual threads (21) over parallel streams; measure with JMH. From Java 24 virtual threads are no longer pinned when blocking inside `synchronized` (JEP 491). `StructuredTaskScope` is still preview through 25.

## Solution Architect takeaways: Chapter 7
- **Conventions:** lambdas max 3 lines (else private named method + method reference); reusable `Comparator`/`Predicate` as `static final` in domain classes; APIs take `java.util.function` interfaces, custom ones need `@FunctionalInterface` + Javadoc reason; no overloads taking different functional interfaces in one position; pipeline functions do not mutate external state, `forEach` only to print/log/send final results; repositories and public APIs return immutable `List`/`Set`/`Map`, never `Stream` without a documented closing convention; ban `parallelStream()`/`.parallel()` in request-handling code unless JMH results are attached to the MR; every `CompletableFuture.*Async` passes an explicit executor; `toMap` always has a merge function (or a comment explaining unique keys).
- **Trade-offs:** lambda (short single-method logic) vs anonymous class (needs own `this`/state, abstract class); method reference (name says it all) vs lambda (long class names, ambiguous overloads); standard vs custom functional interface (checked exceptions, domain contract); stream (filter/transform/group) vs loop (`break`, early return, checked exceptions, three-level nesting); return `List` (moderate data) vs `Stream`/callback (large data); parallel stream (CPU-heavy, splittable, batch) vs dedicated executor (isolation) vs virtual threads (high-volume blocking I/O).
- **ADR candidates:** (1) no parallel streams in request paths; parallel I/O via `Executors.newVirtualThreadPerTaskExecutor()` (21+) or bounded executors, always with timeouts; parallel streams only in CPU-bound batch jobs with a JMH benchmark; static analysis to block `parallelStream` in web packages. (2) Repository methods return immutable `List` or `Page`; large scans via `Consumer` callback that opens and closes the stream inside try-with-resources.
- **Review checklist:** single-method anonymous class -> lambda? lambda > 3 lines? lambda duplicating an existing method -> method reference? `Function<Integer,...>`/`Stream<Integer>` in hot loops? functions mutating outer state? `forEach` used to compute? `toMap` handling duplicate keys and `null` values? `groupingBy` needing ordering or specific map type (factory passed)? public method returning `Stream` (who closes it)? stream reused/stored in a field? `parallel()` without benchmark or with a non-splittable source? blocking I/O inside parallel pipelines or `CompletableFuture` without executor? `peek` for business logic? shared `Random` in parallel streams?
- **Detection:** Sonar `java:S1604` (anonymous class -> lambda), `java:S1612` (lambda -> method reference), `java:S2095` (unclosed resources), `java:S3958` (unused intermediate stream op); IntelliJ inspections; Error Prone `StreamResourceLeak`, `FutureReturnValueIgnored`; ArchUnit rules banning `Collection.parallelStream`/`BaseStream.parallel` in web/service packages; CI grep.
