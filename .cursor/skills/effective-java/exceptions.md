# Exceptions (Items 69-77)

Using exceptions well makes programs readable, reliable, and maintainable; misusing them does the opposite.

## Item 69: Use exceptions only for exceptional conditions
**Rule:** Never use exceptions for ordinary control flow, and do not design APIs that force clients to.

```java
try { int i = 0; while (true) range[i++].climb(); } catch (ArrayIndexOutOfBoundsException e) { }   // Bad
for (Mountain m : range) m.climb();                                                                // Standard idiom
```
The "JVM checks bounds anyway" argument is wrong three ways: JVMs optimize exceptions little, `try/catch` blocks some optimizations, and the JVM already removes redundant bounds checks. Result: ~2x slower for 100 elements; worse, an unrelated out-of-bounds bug inside the loop body is silently swallowed as loop termination.

**API design:** for state-dependent methods provide a state-testing method (`hasNext()` with `next()`) or return `Optional`/a special value. Choose `Optional` when the object is accessed concurrently without sync (state may change between test and call) or the test duplicates work; otherwise a testing method is slightly more readable.
**Internals:** `new SomeException()` runs `Throwable`'s constructor, calling `fillInStackTrace()`: the JVM walks the whole thread stack (cost grows with depth, 100-200 frames is normal in Spring apps). Throwing searches each frame's exception table, unwinding frames. JIT compiles rarely-run throw branches as "uncommon traps": frequent throws deoptimize and recompile (latency jitter). Standard `for (i = 0; i < a.length; i++)` gets range-check elimination; exception tricks do not. `-XX:+OmitStackTraceInFastThrow` (default on): hot code repeatedly throwing implicit exceptions (NPE, `ArithmeticException`, `ArrayIndexOutOfBoundsException`, `ClassCastException`) gets a pre-built exception with no stack trace or message in logs (find older logs for the first full trace).
```java
boolean isNumber(String s) { try { Long.parseLong(s); return true; } catch (NumberFormatException e) { return false; } }   // Bad in a 1M-row import
private static final Pattern DIGITS = Pattern.compile("-?\\d{1,18}");
boolean isNumber(String s) { return DIGITS.matcher(s).matches(); }
return userRepo.findById(id).orElseGet(this::createGuest);       // not try { getById } catch (EntityNotFoundException e)
// Best: parse result is data, not an exception
sealed interface ParseResult permits Parsed, Rejected {}
record Parsed(ImportRow row) implements ParseResult {}
record Rejected(int line, String reason) implements ParseResult {}
switch (parse(n, raw)) { case Parsed(var row) -> repo.save(row); case Rejected(var line, var reason) -> report.reject(line, reason); }
```
**Pitfalls:** an import job was many times slower on files with many bad lines (JFR: `Throwable.fillInStackTrace`) because each cell was validated with `try { parse } catch`. Do not "fix" the cost by disabling stack traces for all exceptions (`writableStackTrace = false`): only for high-volume internal signal exceptions; you lose debug info. The right fix is not using exceptions for normal flow.

## Item 70: Use checked exceptions for recoverable conditions and runtime exceptions for programming errors
**Rule:** Checked if the caller can reasonably recover; runtime for precondition violations (programming errors). When in doubt, unchecked.

| Kind | Meaning |
|---|---|
| Checked exception | "A possible outcome even if you use the API correctly, you must handle it" |
| `RuntimeException` | "You called it wrongly" (`ArrayIndexOutOfBoundsException`) |
| `Error` | reserved for the JVM; do not subclass `Error`, do not throw it except `AssertionError` |

Do not define throwables outside `Exception`/`RuntimeException`/`Error`. Exceptions are objects: add methods with recovery information instead of making callers parse messages (`e.getShortfall()`, not `e.getMessage().split(":")[1]`). Hard case: resource exhaustion (programming error like a huge array, or temporary overload): judge recovery likelihood.
**Internals:** "checked" exists only in the compiler; the `Exceptions` attribute (`throws`) is for compiler/tools. Bytecode can throw undeclared checked exceptions (Kotlin does; "sneaky throw" via generics `<E extends Throwable> void sneakyThrow(Throwable t) throws E { throw (E) t; }` breaks the API contract: do not use in business code). `catch (Exception e)` also swallows `RuntimeException` bugs; `catch (Throwable t)` also catches `OutOfMemoryError`/`StackOverflowError` when the JVM may be unreliable.
```java
public class InsufficientFundsException extends Exception {       // recoverable: ask user to top up
    private final Money shortfall;
    public InsufficientFundsException(Money shortfall) { super("Insufficient funds, shortfall=" + shortfall); this.shortfall = shortfall; }
    public Money getShortfall() { return shortfall; }
}
if (amount.signum() <= 0) throw new IllegalArgumentException("amount must be positive: " + amount);   // programming error: unchecked
// Best: expected business outcomes as types; exceptions only for programming errors and infrastructure faults
public sealed interface ChargeResult permits Charged, Declined {}
public record Declined(DeclineReason reason, Money shortfall) implements ChargeResult {}
```
**Senior view:** in backend services few failures are truly recoverable at the call site; infrastructure failures (DB down, timeout) are retried higher up or returned to the client, so frameworks like Spring convert most to unchecked. Expected business outcomes (payment declined, out of stock) should usually be return values.
**Java 10-21:** sealed interface + records (16/17) + pattern `switch` (21) make typed results natural; helpful NPE messages (14, default 15).

## Item 71: Avoid unnecessary use of checked exceptions
**Rule:** Use checked exceptions only when correct API use cannot prevent the failure and the caller can do something useful.

**Why:** each checked exception forces `try/catch` or `throws` on all callers; if every caller writes `throw new AssertionError()` or `e.printStackTrace(); System.exit(1);` it should be unchecked. The burden is largest when it is the sole checked exception: the only reason for `try` and the only thing keeping the method out of streams.
- Alternatives: return `Optional` (loses the reason); split into a state-testing method + action throwing unchecked (`if (obj.actionPermitted(args)) obj.action(args); else { ... }`). Preference: unchecked if the caller cannot recover; `Optional` if it can; checked only if `Optional` lacks information. The split shares item 69's limits (concurrent access, duplicated work).
- Decision flow: caller error -> unchecked (`IllegalArgumentException`, `IllegalStateException`, `NullPointerException`); caller cannot do anything useful -> unchecked handled at the boundary; can recover, no reason needed -> `Optional`; needs reason + expected business result -> `Result` (sealed + records); rare fault -> checked with accessors.
**Internals:** standard functional interfaces (`Function`, `Supplier`, `Consumer`) declare no `throws`, so lambdas in `stream.map(...)` cannot throw checked exceptions (compiler rule); the common workaround wraps in unchecked (`UncheckedIOException`, Java 8), which is verbose and loses context if wrapped hastily.
```java
public Optional<Config> tryParse(String json) { ... }            // no reason needed
public Config parse(String json) { ... }                         // throws ConfigParseException extends RuntimeException
public sealed interface Parse<T> permits Parse.Ok, Parse.Err {   // best: typed result usable in streams
    record Ok<T>(T value) implements Parse<T> {}
    record Err<T>(String file, int line, String reason) implements Parse<T> {}
}
```
**Pitfalls:** one bad config of 200 files crashed startup with a log of only `RuntimeException: ConfigParseException` (no file name) after a hasty lambda wrap; use a result type with file and line, report all failures at once, and decide which files are mandatory.
**Java 10-21:** structured concurrency (preview through 25) gathers exceptions from several subtasks.

## Item 72: Favor the use of standard exceptions
**Rule:** Reuse standard exceptions when the situation matches their documented semantics.

| Exception | Use when |
|---|---|
| `IllegalArgumentException` | non-null parameter has an inappropriate value |
| `IllegalStateException` | object state is inappropriate for the call |
| `NullPointerException` | null where prohibited |
| `IndexOutOfBoundsException` | index out of range |
| `ConcurrentModificationException` | concurrent modification detected where prohibited |
| `UnsupportedOperationException` | object does not support the method (optional operation) |

- Null where prohibited throws `NullPointerException`, not `IllegalArgumentException`. Never throw `Exception`, `RuntimeException`, `Throwable`, `Error` directly.
- IAE vs ISE: if no argument value would have worked, `IllegalStateException`; otherwise `IllegalArgumentException` (book's deck-dealing example).
- Reuse by documented semantics, not by name (`ArithmeticException`, `NumberFormatException` are reasonable for number-like types). To add information subclass the standard exception (Item 75). Exceptions are `Serializable`: one reason not to invent classes needlessly. `ConcurrentModificationException` is only a hint: concurrent modification cannot be detected reliably.
```java
Objects.requireNonNull(order, "order");
Objects.checkIndex(lineNo, order.lines().size());                  // Java 9: standard IOOBE with index and length
if (qty <= 0) throw new IllegalArgumentException("qty must be > 0: " + qty);
if (order.isCancelled()) throw new OrderStateException(order.id(), order.status(), "reserve");
// custom exception only when upper layers need data (409 mapping), extending the standard one
public final class OrderStateException extends IllegalStateException { ... orderId(), status() ... }
```
**Java 10-21:** `Objects.requireNonNull` (7), `checkIndex`, `checkFromToIndex`, `checkFromIndexSize` (9); `UncheckedIOException` (8) wraps `IOException`.

## Item 73: Throw exceptions appropriate to the abstraction
**Rule:** Higher layers catch lower-level exceptions and throw ones in their own terms (exception translation), keeping the cause (chaining).
```java
public User load(long id) throws SQLException { ... }          // Bad: JDBC leaks into the domain API
try { return dao.find(id); }
catch (SQLException cause) { throw new UserLookupException(id, cause); }   // getCause() preserved
```
JDK example: `AbstractSequentialList.get` catches `NoSuchElementException` and throws `IndexOutOfBoundsException` as the `List` contract requires. Do not overuse: better to prevent lower-layer failures (check parameters first) or handle and log them below. Pass the cause to the superclass `Throwable` constructor; exceptions without one use `initCause` (assignable once, else `IllegalStateException`).
**Internals:** `Throwable` has a `cause` field; `printStackTrace()` prints the outer exception, then each cause as `Caused by:` with shared frames collapsed to `... N more`. Logging frameworks print the full chain when the exception is the last argument of the log call; logging only `e.getMessage()` loses it. New exceptions still call `fillInStackTrace` (negligible for rare errors).
```java
catch (SQLException e) { throw new OrderException("save failed: " + e.getMessage()); }       // Bad: lost cause and trace
catch (DataAccessException e) { return ResponseEntity.status(500).body(e.getMessage()); }    // Bad: leaks SQL/table names to client
catch (DuplicateKeyException e) { throw new DuplicateOrderException(o.id(), e); }            // Good (repository)
// Best: sealed DomainException tree + one central handler
public sealed abstract class DomainException extends RuntimeException permits NotFoundException, ConflictException, BusinessRuleException {
    private final String code;
    protected DomainException(String code, String message, Throwable cause) { super(message, cause); this.code = code; }
}
HttpStatus status = switch (e) { case NotFoundException n -> HttpStatus.NOT_FOUND; case ConflictException c -> HttpStatus.CONFLICT; case BusinessRuleException b -> HttpStatus.UNPROCESSABLE_ENTITY; };
```
**Pitfalls:** a pentest found raw PostgreSQL errors (table, constraint, partial SQL) in API responses because a controller returned `e.getMessage()`; use domain exceptions with codes, a central handler, client messages from an error-code catalog only, raw detail only in logs with a trace id.
**Java 10-21:** exhaustive pattern `switch` over a sealed exception hierarchy; Spring 6 `ProblemDetail` follows RFC 9457 (replacing RFC 7807).

## Item 74: Document all exceptions thrown by each method
**Rule:** Document every exception with `@throws`. Declare each checked exception in `throws`. Do not declare unchecked exceptions in `throws`.
```java
/** @throws NotFoundException if no record has key k   @throws NullPointerException if k is null */
public Data load(String k) throws NotFoundException { ... }
```
- Never `throws Exception`/`Throwable` on a public method (except `main`).
- Unchecked exceptions must also be documented: they are preconditions, especially important for interfaces. An `@throws` without `throws` visually signals unchecked.
- If many methods throw the same exception for the same reason, document once on the class ("All methods throw NullPointerException if a null reference is passed"). The book admits listing all unchecked exceptions is not always possible (evolving classes may add new unchecked ones compatibly).
```java
/// Returns [Declined] with the issuer code when the card is declined; this is an expected result.
/// @throws IllegalArgumentException if `amount` is not positive
/// @throws GatewayUnavailableException if the provider cannot be reached; safe to retry with the same idempotency key
ChargeResult charge(Card card, Money amount, IdempotencyKey key);
```
**Senior view:** for REST APIs exception docs are the error codes and HTTP statuses in OpenAPI; state which errors are retryable and whether an idempotency key is required (the part clients need most and often missing).
**Java 10-21:** Markdown doc comments `///` (23, JEP 467); `@throws` unchanged.

## Item 75: Include failure-capture information in detail messages
**Rule:** The detail message should contain the values of all parameters and fields that contributed to the failure.

**Why:** the stack trace may be the only information an engineer has; `IndexOutOfBoundsException` should carry lower bound, upper bound, and index so you can tell off-by-one from a crazy value or a broken invariant.
```java
public IndexOutOfBoundsException(int lowerBound, int upperBound, int index) {
    super(String.format("Lower bound: %d, Upper bound: %d, Index: %d", lowerBound, upperBound, index));
    this.lowerBound = lowerBound; this.upperBound = upperBound; this.index = index;
}
```
Best: constructor takes the data and generates the message, plus accessors (matter most for checked exceptions where data aids recovery). No passwords/keys in messages; no prose (messages are for engineers, not end users). Since Java 9 `IndexOutOfBoundsException` has an `int` index constructor but no bounds.
**Internals:** `toString()` is the fully qualified class name + `": "` + `getMessage()`. Helpful NPE messages (JEP 358, 14, default 15) are computed lazily from bytecode (names the failed operation and null expression; without `-g`, locals show as `<local4>`). `-XX:+OmitStackTraceInFastThrow` can strip message and trace from repeated hot NPEs; self-thrown exceptions with good messages are unaffected. Hot-path exceptions are an Item 69 violation, not a reason to omit data.
```java
throw new IllegalStateException("Cannot ship order %s in status %s (expected PAID)".formatted(order.id(), order.status()));
throw new PaymentException("Charge failed for card ****" + card.last4() + ", provider code=" + resp.code(), cause);
public QuotaExceededException(TenantId tenant, long limit, long requested) {
    super("Quota exceeded: tenant=%s, limit=%d, requested=%d".formatted(tenant, limit, requested));
    ...
}
log.error("quota check failed, traceId={}", traceId, e);
```
**Pitfalls:** an incident dragged on because logs had only `java.lang.NullPointerException` (fast-throw omission; first-occurrence log rotated): find startup logs or run with `-XX:-OmitStackTraceInFastThrow`; fix root cause with `Objects.requireNonNull` with a message at service entry. `throw new IllegalStateException("Invalid state")` (which state? which object?), `new RuntimeException(e.getMessage())` (lost cause), full card numbers in messages (leak into central logs, sometimes responses).

## Item 76: Strive for failure atomicity
**Rule:** A failed call should leave the object in the state it had before. If not possible, document the resulting state.

| Technique | Example |
|---|---|
| 1. Immutable objects | atomicity for free (Item 17) |
| 2. Check parameters before acting | `Stack.pop` checks `size == 0` before decrementing |
| 3. Order failable work before any mutation | `TreeMap.put` fails at lookup (wrong key type) before touching the tree |
| 4. Work on a temporary copy, then replace | sort copies the list into an array |
| 5. Recovery/rollback code | rare, mostly disk-based structures |

```java
public Object pop() {
    if (size == 0) throw new EmptyStackException();   // without it: negative size, later failure, wrong-layer exception
    Object result = elements[--size]; elements[size] = null; return result;
}
```
Not always achievable (after `ConcurrentModificationException` the object may be corrupt; `Error` needs none) nor always worth it (cost/complexity). Book rule: exceptions in a method's spec should leave the object as before; otherwise the docs must say what state it is in.
**Internals:** `try/catch` costs nothing on the normal path (exception table rows `[from, to, target, type]`); on throw the JVM finds the first matching row else unwinds the frame (Item 69). `finally` has no bytecode of its own: `javac` copies the finally code to every exit (normal, each catch) plus an "any" handler that runs it and rethrows. Try-with-resources compiles to `try/finally` with `addSuppressed`. Exception tables and `finally` guarantee cleanup code runs; they do not restore object state: atomicity is a design matter (check order, copies, immutability).
```java
// Bad: price already mutated when orElseThrow fails
cart.items().forEach(i -> i.setPrice(i.price().multiply(RATE)));  Coupon c = couponRepo.find(code).orElseThrow(); cart.setCoupon(c);
// Good: failable parts first
Coupon c = couponRepo.find(code).orElseThrow(() -> new CouponNotFoundException(code));  c.checkApplicable(cart); /* then mutate */
// Best: immutable record, compute new, replace once; shared state via AtomicReference
public Cart withCoupon(Coupon c) { c.checkApplicable(this); return new Cart(items.stream().map(i -> i.withPrice(i.price().multiply(c.rate()))).toList(), Optional.of(c)); }
current.updateAndGet(cart -> cart.withCoupon(coupon));   // function must be side-effect free: retried under contention
// Multiple tables: one transaction; multiple services: outbox or saga with compensation
```
**Pitfalls:** an in-memory config cache ended half old/half new after a failed reload (overwrote keys of a live `ConcurrentHashMap`, threw at key 40): parse and validate into a new immutable `Map` and swap a `volatile` reference once; on failure keep old config and alert.
**Java 10-21:** records (16) and `List.copyOf` (10) make "compute new then swap" cheap; `synchronized` pinning on virtual threads fixed in Java 24 (JEP 491).

## Item 77: Don't ignore exceptions
**Rule:** Never leave a `catch` block empty. If ignoring is correct, comment why and name the variable `ignored`.
```java
try { ... } catch (SomeException e) { }                                  // Bad: turns off the fire alarm

int numColors = 4;   // default, enough for any map
try { numColors = f.get(1L, TimeUnit.SECONDS); }
catch (TimeoutException | ExecutionException ignored) { /* Use default: minimum is good but not mandatory */ }
```
Applies to checked and unchecked alike; handling properly may avoid the failure, and merely propagating lets the program fail fast with debug information. Book's reasonable ignore: failure closing a `FileInputStream` after reading (still log if frequent).
**Internals:** `Thread.interrupt()` only sets a flag; blocking methods (`sleep`, `wait`, `BlockingQueue.take`, `Future.get`) check it, clear it, throw `InterruptedException`. Swallowing it loses the stop signal (`shutdownNow()` and task cancellation rely on it). `executor.submit(task)` captures any exception into the `Future` (lost if nobody calls `get()`); `execute(task)` routes it to the thread's `UncaughtExceptionHandler` (stderr by default). `CompletableFuture` also holds exceptions: a chain with no `exceptionally`/`handle`/`join` fails silently.
```java
executor.execute(() -> reportService.generate(id));                       // not submit(...) with the Future dropped
while (!Thread.currentThread().isInterrupted()) {
    try { process(queue.take()); }
    catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }   // restore flag, exit loop
    catch (RuntimeException e) { log.error("failed to process message", e); }        // one bad message does not kill the worker
}
CompletableFuture.runAsync(() -> reportService.generate(id), executor)
    .exceptionally(e -> { log.error("report {} failed", id, e); metrics.increment("report.failed"); return null; });
try { Files.deleteIfExists(tempFile); } catch (IOException _) { /* temp file; nightly cleanup removes it */ }   // Java 22 unnamed variable
catch (PoisonMessageException e) { dlq.send(msg, e); ack(msg); }          // poison message -> dead-letter queue, no infinite retry
```
**Pitfalls:** daily report silently stopped for two weeks: `executor.submit(...)` with the `Future` dropped, a schema change made the task throw. Fix with `exceptionally` + log + metric, and alert if the job has not succeeded in 24 hours. Always restore the interrupt flag (`Thread.currentThread().interrupt()`); do not use `e.printStackTrace()` instead of logging.
**Java 10-21:** `_` (22) clarifies "intentionally unused" but does not replace the explanatory comment; structured concurrency (preview through 25) does not lose subtask failures; virtual threads (21) use the same interrupt mechanism.

## Solution Architect takeaways: Chapter 10
- **Conventions:** three error classes handled differently: programming errors (`IAE`, `ISE`, `NPE`: fail fast, fix code), expected business outcomes (out of stock, card declined: typed result or domain exception with a code), infrastructure faults (DB, network, timeout: bounded retry or 503). One root unchecked `DomainException` tree per service with stable codes mapping to HTTP (NotFound 404, Conflict 409, BusinessRule 422, Forbidden 403). Translate at each layer boundary (repository/adapter translate infrastructure errors; controllers never see `SQLException`, `IOException`, third-party SDK exceptions); always keep the cause (ban `new XException(e.getMessage())`); one central handler (`@RestControllerAdvice`) maps to RFC 9457 Problem Details (`type`, `title`, `status`, `detail`, plus `code` and `traceId`), never returning stack traces or raw infrastructure messages. Log exactly once at the final handler (central HTTP handler, consumers, schedulers): middle layers either log or rethrow, not both; 4xx at WARN without stack, 5xx at ERROR with stack and trace id. Retry only classified transient failures (timeout, 503, DB deadlock, connection errors) with exponential backoff + jitter, a max count, only for idempotent operations or with an idempotency key. Always timeouts on external calls plus a circuit breaker. Message consumers: transient -> retry; poison -> dead-letter queue with reason. No secrets or personal data in messages; user-facing text from an error-code catalog with localization. Not found in optional queries returns `Optional`. Error codes are API contract in OpenAPI (new code compatible, removing code breaking).
- **Trade-offs:** checked exception (rare fault, nearby recovery with details: libraries, low-level I/O; avoid in service business code and lambdas) vs unchecked domain exception + central handler (multi-layer web services; no compiler reminder, needs docs and tests) vs `Optional` (absence without reason) vs `Result` sealed + records (several expected outcomes with data, bulk processing; no stack trace cost; callers must unwrap) vs retry (transient, idempotent, bounded; unbounded causes retry storms) vs fail fast (programming errors, bad startup config, open circuit) vs error codes in responses (public APIs; stable contract, catalog to manage).
- **ADR candidates:** (1) per-service unchecked `DomainException` tree with stable codes, repositories/adapters translate with cause, central handler to RFC 9457 with `code` and `traceId`, transient dependency errors to 503 + `Retry-After`, error-code catalog in OpenAPI, sealed `Result` allowed for expected business outcomes. (2) "Log or throw, not both": only central HTTP handler and message-receiving layers log; empty catch blocked in CI unless variable named `ignored`/`_` with a comment; shared retry library (e.g. Resilience4j) with standard config (max attempts, exponential backoff with jitter, retryable exception list); non-idempotent operations explicitly marked as excluded.
- **Review checklist:** no empty catch (intentional ones use `ignored`/`_` + comment); `InterruptedException` restores the flag or rethrows; cause passed on translation; no direct `Exception`/`RuntimeException`/`Throwable` throws, no `throws Exception` on public methods; no catching `Throwable`/`Error` except at top-level entry points; no exceptions for normal flow (parse, search, existence checks); no infrastructure exceptions in service/domain signatures; controllers never return `e.getMessage()` or stack traces; new exceptions have value-bearing messages, accessors, no secrets/PII; each exception logged once, no log-and-rethrow; `executor.submit`/`CompletableFuture` results handled (`get`, `join`, `exceptionally`, `handle`); retry only for listed transient exceptions, bounded, backoff, idempotent; state-changing methods check parameters and do failable work before mutating; `@throws` for every contract exception and OpenAPI error codes; `Objects.requireNonNull` with parameter names; IAE vs ISE per Item 72.
- **Detection:** Checkstyle `EmptyCatchBlock`, `IllegalThrows`, `IllegalCatch`; PMD `EmptyCatchBlock`, `AvoidCatchingGenericException`, `PreserveStackTrace`, `AvoidPrintStackTrace`, `AvoidUsingExceptionsAsFlowControl`; SpotBugs `DE_MIGHT_IGNORE`; Sonar `java:S108`, `S2142`, `S112`, `S1181`; Error Prone `CatchAndPrintStackTrace`, `FutureReturnValueIgnored`; ArchUnit forbidding `java.sql` (and other infrastructure types) in service/web signatures; JFR exceptions-per-second metric for control-flow abuse.
