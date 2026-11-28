# Concurrency (Items 78-84)

Synchronization is not only mutual exclusion but also visibility. Never call alien code while holding a lock. Think in tasks and executors, not threads.

## Item 78: Synchronize access to shared mutable data
**Rule:** When multiple threads share mutable data, every read and write must be synchronized. Better: do not share mutable data.

Synchronization does two jobs: mutual exclusion (no thread sees a half-updated state) and visibility (a thread entering a block sees all earlier changes under the same lock). Reads/writes of variables (except `long`, `double`) are atomic, but atomic does not mean visible.
```java
private static boolean stopRequested;   // Bad: loop may never terminate (JIT hoists the read)
Thread bg = new Thread(() -> { int i = 0; while (!stopRequested) i++; });
private static volatile boolean stopRequested;   // fix: visibility only, no exclusion needed
```
The book's second fix: synchronized `requestStop()` and `stopRequested()`: both sides must synchronize (here for visibility only; a `boolean` access is already atomic).
```java
private static volatile int nextSerialNumber = 0;
public static int generateSerialNumber() { return nextSerialNumber++; }   // Bad: read then write, two threads get the same number
private static final AtomicLong nextSerialNum = new AtomicLong();
public static long generateSerialNumber() { return nextSerialNum.getAndIncrement(); }
```
- Synchronizing only the write side is not enough. Never use `Thread.stop`; stop threads with a cooperative flag.
- "Effectively immutable" objects only need synchronization at hand-off (safe publication): static field initialized, `volatile` field, `final` field, field guarded by a lock, or concurrent collection.

**Internals:** the Java Memory Model promises only through happens-before. If A happens-before B, B sees A's result; without an edge the JVM may show stale values forever. Key edges: program order within a thread; unlock of a monitor -> later lock of the same monitor; volatile write -> later volatile read of the same variable; `Thread.start()` -> everything in the new thread; everything in a thread -> `join()` returning. `final` fields are frozen when the constructor ends. Hardware: store buffers and CPU reordering; bigger issue is JIT: C2 sees the loop never writes `stopRequested` and hoists the read out (valid per JMM): works in the interpreter, hangs after JIT compilation, hence "only on production". `volatile` forbids register caching and adds a barrier (on x86 a `lock`-prefixed instruction) that flushes the store buffer and forbids reordering prior writes after it. Atomics use CAS (`lock xadd` or compare-and-swap loop): no lock, no blocking.
```java
// Bad: running is a plain boolean; reload mutates the live map (readers see half-updated state)
public void reload(Map<String, String> fresh) { config.clear(); config.putAll(fresh); }
// Good: volatile flag + immutable map swapped by reference (safe publication)
private volatile boolean running = true;
private volatile Map<String, String> config = Map.of();
public void reload(Map<String, String> fresh) { config = Map.copyOf(fresh); }
// Best: record config in AtomicReference; stop via executor interrupt
public record AppConfig(URI endpoint, Duration timeout) {}
private final AtomicReference<AppConfig> config;
public void run() { while (!Thread.currentThread().isInterrupted()) poll(config.get().endpoint()); }   // shutdownNow() sends interrupt
```
**Pitfalls:** a batch service did not stop on deploy (plain `boolean running`, hot loop compiled by C2) and lost in-flight data after the grace period. Fix: `volatile`, stop via `shutdownNow()` plus interrupt check, a stop test with timeout. Cheapest option: do not share (confine mutable data to one thread or share only immutable objects); prefer replacing the reference to an immutable object (copy-on-write) over mutating under a lock.
**Java 10-21:** `LongAdder` beats `AtomicLong` under high contention. Java 21: `synchronized` in virtual threads can pin the carrier; use `ReentrantLock` for long blocking sections. JDK 24 (JEP 491): `synchronized` no longer pins in most cases (still pins with native frames). Java 9 `VarHandle` acquire/release modes for low-level library code.

## Item 79: Avoid excessive synchronization
**Rule:** Never cede control to the client inside a synchronized region. Do as little work as possible while holding a lock.

Alien method = one you do not control (overridable method, function object supplied by client). Calling it under a lock risks exceptions, deadlock, or data corruption.
```java
private void notifyElementAdded(E element) {
    synchronized (observers) { for (SetObserver<E> observer : observers) observer.added(this, element); }   // Bad
}
```
| Observer does | Result |
|---|---|
| Unregisters itself at element 23 | `ConcurrentModificationException`: reentrant lock, same thread, so it modifies the list being iterated |
| Asks another thread to unregister and waits (`executor.submit(...).get()`) | Deadlock: background thread needs the lock the main thread holds |
| Worst case | Invariant temporarily broken when the alien method is called; reentrant call sees corrupt data silently |

```java
List<SetObserver<E>> snapshot;                                      // open call on a snapshot
synchronized (observers) { snapshot = new ArrayList<>(observers); }
for (SetObserver<E> o : snapshot) o.added(this, element);           // called outside the lock
private final List<SetObserver<E>> observers = new CopyOnWriteArrayList<>();   // best: copy on write, iterate without lock
```
- The real cost of synchronization on multicore is contention, lost parallelism and memory synchronization, not acquiring the lock.
- Mutable class: choose external synchronization (like `java.util`) or internal (like `java.util.concurrent`); choose internal only when it yields significantly higher concurrency. `StringBuffer` was replaced by `StringBuilder`, `Random` by `ThreadLocalRandom`. If unsure do not synchronize internally, but document not thread-safe (Item 82). Internal sync techniques: lock splitting, lock striping, nonblocking concurrency control. A method modifying a static field callable by many threads must synchronize internally (clients cannot).

**Internals:** intrinsic locks are reentrant (monitor stores owner thread + counter; `ReentrantLock` uses hold count). CME arises because the observer calls `removeObserver` on the iterating thread: the lock lets it in, `ArrayList.remove` bumps `modCount`, the next `next()` compares and throws. Deadlock via another thread: main holds `observers` and blocks in `get()`, the background thread needs the same lock (visible in a thread dump). `CopyOnWriteArrayList` holds an array in a `volatile` field: each write locks, copies, modifies, reassigns; iterators keep the old array so never throw CME; good for rarely-changing, often-iterated listener lists.
```java
public synchronized void publish(OrderPlaced e) { for (OrderListener l : listeners) l.onOrderPlaced(e); }   // Bad: listener's 2s HTTP call blocks everyone
private final List<OrderListener> listeners = new CopyOnWriteArrayList<>();       // Good
public void publish(OrderPlaced e) { for (OrderListener l : listeners) l.onOrderPlaced(e); }                 // open call, no lock
// Best: async per listener on virtual threads; one failing listener does not block others
exec.submit(() -> { try { l.onOrderPlaced(e); } catch (RuntimeException ex) { log.warn("listener failed", ex); } });
```
**Pitfalls:** order API p99 jumped to seconds whenever email was slow: hundreds of threads `BLOCKED` on `OrderEventPublisher` because the email listener ran inside a synchronized method; fix: `CopyOnWriteArrayList`, async listeners with timeout, email through a queue. Logging, metrics, callbacks, and `equals`/`hashCode` of client-supplied objects are alien calls. `ConcurrentHashMap.computeIfAbsent` runs the mapping function under the bin lock: no heavy work, no re-entering the map.
**Java 10-21:** before JDK 24, blocking I/O inside `synchronized` pinned the carrier of a virtual thread; JEP 491 removes most of that, but long lock holds remain a design bug.

## Item 80: Prefer executors, tasks, and streams to threads
**Rule:** Use the Executor Framework with tasks (`Runnable`, `Callable`); do not write your own queues or manage `Thread`s.
```java
ExecutorService exec = Executors.newSingleThreadExecutor();
exec.execute(runnable);
exec.shutdown();                          // forgetting shutdown may keep the JVM alive
ExecutorService pool = Executors.newFixedThreadPool(8);
Future<Integer> f = pool.submit(() -> compute());
```
| Type | Use when |
|---|---|
| `newCachedThreadPool` | small programs, light load; heavy load creates unbounded threads |
| `newFixedThreadPool` or `ThreadPoolExecutor` directly | production servers under heavy load |
| `ScheduledThreadPoolExecutor` | periodic/timed work |
| `ForkJoinPool` | divide and conquer, work stealing; parallel streams use it |

A `Thread` is both unit of work and execution mechanism; the executor separates them (task = unit, executor = policy, changeable without touching tasks). `ExecutorCompletionService` returns results in completion order; `invokeAll`/`invokeAny` wait for many tasks; `awaitTermination` waits for shutdown. In a cached pool tasks are handed directly to a thread (a new one if none idle); a server already using all its CPU gains nothing from more threads.

**Internals:** `ThreadPoolExecutor` = a `BlockingQueue<Runnable>` + a set of `Worker`s (each loops: take task, run). Pool state and worker count live in one `AtomicInteger ctl` updated by CAS. `execute(task)`: workers < `corePoolSize` -> new worker runs it; else offer to queue; queue full -> new worker up to `maximumPoolSize`; still no -> `RejectedExecutionHandler`. The pool only exceeds core when the queue is full: `newFixedThreadPool` uses an unbounded `LinkedBlockingQueue` (never rejects; queue grows until heap is gone); `newCachedThreadPool` uses `SynchronousQueue`, max `Integer.MAX_VALUE` (unbounded threads). Rejection policies: `AbortPolicy` (default, throws `RejectedExecutionException`), `CallerRunsPolicy` (caller runs it: natural back-pressure), `DiscardPolicy` (silent drop), `DiscardOldestPolicy`. Task exceptions: with `execute` the worker dies and is replaced (stack trace to stderr); with `submit` it is wrapped in the `Future` and lost unless `get()` is called. `ForkJoinPool`: per-worker deque; owner takes from the head, idle workers steal from the tail. Virtual threads: `newVirtualThreadPerTaskExecutor()` creates one per task, run on a small carrier pool (a dedicated `ForkJoinPool`, default = CPU count); blocking I/O or park copies the stack to heap and unmounts; pinning = cannot unmount (inside `synchronized` before JDK 24; still with native frames).
```java
new Thread(() -> reportService.build(req)).start();       // Bad: unbounded, unnamed, errors lost, cannot stop
private final ExecutorService reportPool = new ThreadPoolExecutor(
    4, 8, 60, TimeUnit.SECONDS, new ArrayBlockingQueue<>(200),
    Thread.ofPlatform().name("report-", 0).factory(), new ThreadPoolExecutor.CallerRunsPolicy());
@PreDestroy void stop() throws InterruptedException {
    reportPool.shutdown();
    if (!reportPool.awaitTermination(30, TimeUnit.SECONDS)) reportPool.shutdownNow();
}
// Java 21 best: blocking I/O tasks, one virtual thread per task, cap dependency load with a Semaphore
private final Semaphore pricingBulkhead = new Semaphore(50);
try (var exec = Executors.newVirtualThreadPerTaskExecutor()) {            // close() waits for all tasks
    List<Future<Quote>> fs = skus.stream().map(sku -> exec.submit(() -> {
        pricingBulkhead.acquire();
        try { return pricingClient.quote(sku, Duration.ofSeconds(2)); } finally { pricingBulkhead.release(); }
    })).toList();
    for (Future<Quote> f : fs) { try { out.add(f.get()); } catch (ExecutionException e) { throw new QuoteFailedException(e.getCause()); } }
}
```
**Pitfalls:** a webhook service on `newFixedThreadPool(10)` with an unbounded queue died of `OutOfMemoryError` when the downstream was slow for 20 minutes (no rejection, no queue metric): use a bounded queue, return 429/503 on rejection, measure queue size, move durable work to a message queue. `submit` without reading the `Future` swallows exceptions. Parallel streams and `CompletableFuture.supplyAsync` without an executor share `ForkJoinPool.commonPool()`; blocking I/O there slows everything.
**Java 10-21:** Java 19+: `ExecutorService` is `AutoCloseable`. Java 21: `Executors.newVirtualThreadPerTaskExecutor()`; do not pool virtual threads, limit concurrency with `Semaphore`. `CompletableFuture` composes async tasks. `StructuredTaskScope` is still preview through JDK 25. Scoped Values (final in JDK 25) replace `ThreadLocal` with very many virtual threads.

## Item 81: Prefer concurrency utilities to wait and notify
**Rule:** `wait`/`notify` are "concurrency assembly". Use executors, concurrent collections, and synchronizers; touch `wait`/`notify` only in legacy code.

**Concurrent collections**
```java
private static final ConcurrentMap<String, String> map = new ConcurrentHashMap<>();
public static String intern(String s) {
    String result = map.get(s);                 // get first: ConcurrentHashMap is optimized for reads
    if (result == null) { result = map.putIfAbsent(s, s); if (result == null) result = s; }
    return result;
}                                               // ~6x faster than String.intern
```
You cannot exclude concurrent activity on a concurrent collection (locking only slows it), nor compose several calls atomically; use the built-in atomic ops. Prefer `ConcurrentHashMap` over `Collections.synchronizedMap`. `BlockingQueue.take` blocks when empty: the basis of producer-consumer.

**Synchronizers:** `CountDownLatch` (example: timing harness with `ready`/`start`/`done` latches; executor must have at least `concurrency` threads or thread-starvation deadlock), `Semaphore` (limit concurrent users), `CyclicBarrier` (reusable rendezvous), `Exchanger`, `Phaser` (most powerful). For interval timing always use `System.nanoTime`, never `currentTimeMillis`; for real benchmarks use JMH.

**If you must use `wait`:**
```java
synchronized (obj) {
    while (<condition does not hold>)   // ALWAYS a loop, never an if
        obj.wait();
    ...
}
```
A loop because a thread may wake while the condition is false: another thread took the lock first, `notify` on a public object by mistake or malice, `notifyAll` wakes all, spurious wakeups. Prefer `notifyAll` to `notify`.

**Internals:** `wait` releases the monitor, enters the object's wait set, sleeps; once notified it must reacquire the monitor, and state may have changed in between (hence recheck). Most synchronizers are built on `AbstractQueuedSynchronizer` (AQS): an `int state` changed by CAS + a queue of waiters (`LockSupport.park`/`unpark`); `CountDownLatch`, `Semaphore`, `ReentrantLock` interpret `state` differently. `ConcurrentHashMap` (Java 8+): array of bins; reads are lock-free (volatile reads); writing an empty bin uses CAS, a non-empty bin locks only its head node; long bins become trees. State-dependent atomic ops (`putIfAbsent`, `computeIfAbsent`, `merge`) run wholly under one bin lock.
```java
public synchronized Job take() throws InterruptedException { if (jobs.isEmpty()) wait(); return jobs.removeFirst(); }   // Bad: if + spurious wakeup
public synchronized void put(Job j) { jobs.addLast(j); notify(); }                                                // Bad: may wake the wrong thread
HttpClient c = clients.get(host); if (c == null) { c = buildClient(host); clients.put(host, c); }                   // Bad: check-then-act race
private final BlockingQueue<Job> jobs = new ArrayBlockingQueue<>(1_000);       // Good: put blocks when full (back-pressure)
HttpClient c = clients.computeIfAbsent(host, this::buildClient);                // atomic, created once
// Best: let the executor manage the queue and workers; wait with a timeout
List<Future<Result>> results = exec.invokeAll(tasks, 30, TimeUnit.SECONDS);     // overdue tasks are cancelled
for (Future<Result> f : results) if (f.state() == Future.State.SUCCESS) save(f.resultNow());   // Java 19+
```
**Pitfalls:** an exchange-rate cache used `get` then `put` on a `ConcurrentHashMap`: hundreds of concurrent startup requests all called the external API and got blocked for exceeding quota. Fix: `computeIfAbsent` holding one `CompletableFuture` per key; no direct network call inside the mapping function. Modifying the same map from `computeIfAbsent` can throw `IllegalStateException: Recursive update` or hang. Swallowing `InterruptedException` without `interrupt()` loses the stop signal.

## Item 82: Document thread safety
**Rule:** Every class must document its thread-safety level. The `synchronized` keyword is not documentation.

| Level | Meaning | Example |
|---|---|---|
| Immutable | no external synchronization | `String`, `Long`, `BigInteger` |
| Unconditionally thread-safe | mutable, enough internal sync | `AtomicLong`, `ConcurrentHashMap` |
| Conditionally thread-safe | some call sequences need external sync | iterator of `Collections.synchronizedMap` |
| Not thread-safe | clients must synchronize | `ArrayList`, `HashMap` |
| Thread-hostile | unsafe even with external sync | method mutating static field unsynchronized |

For conditionally thread-safe classes document which call sequences need external sync and which lock to take. Document the level of static factories too (like `Collections.synchronizedMap`). Annotations `@Immutable`, `@ThreadSafe`, `@NotThreadSafe` (from Java Concurrency in Practice) make it short.
```java
Map<K, V> m = Collections.synchronizedMap(new HashMap<>());
Set<K> s = m.keySet();
synchronized (m) { for (K key : s) key.f(); }       // lock on m, NOT s
```
**Private lock object**
```java
private final Object lock = new Object();           // final: cannot be reassigned by mistake
public void foo() { synchronized (lock) { ... } }
```
A public lock (`synchronized` on `this`) lets a client hold it forever: denial of service. A private lock prevents that and subclass interference. Use only for unconditionally thread-safe classes.

**Internals:** any object can be a monitor; the header's mark word holds the lock state. Uncontended locks are taken by cheap CAS; under contention the JVM "inflates" to a full monitor with a wait queue. `synchronized` on a method is just the `ACC_SYNCHRONIZED` flag; a block is `monitorenter`/`monitorexit`. Javadoc does not print the modifier, so it is no contract. `synchronized (yourService) { Thread.sleep(Long.MAX_VALUE); }` blocks all your synchronized methods; a private lock object cannot be reached.
```java
private static final SimpleDateFormat FMT = new SimpleDateFormat("HH:mm");   // Bad: not thread-safe, shared; no docs
public int available() { return tokens; }                                      // Bad: unsynchronized read

/** Rate limiter. Unconditionally thread-safe: all methods usable from many threads without external sync. */
@ThreadSafe
public final class RateLimiter {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm");   // immutable
    private final Object lock = new Object();
    @GuardedBy("lock") private int tokens;
    public boolean tryAcquire() { synchronized (lock) { if (tokens == 0) return false; tokens--; return true; } }
}
// Best: immutable policy as a record; mutable token counting from a documented library (Resilience4j, Bucket4j)
public record RateLimitPolicy(int permitsPerSecond, Duration burstWindow) { ... }
```
**Pitfalls:** financial reports occasionally had wrong dates or odd `NumberFormatException`: a static shared `SimpleDateFormat` inside an undocumented internal wrapper. Fix: `DateTimeFormatter`, state thread-safety in Javadoc of every shared utility class. Document at interface level when possible. `@GuardedBy` is both documentation and checked by Error Prone. Spring singleton beans are called by many threads by default: mutable fields in a bean are a smell.

## Item 83: Use lazy initialization judiciously
**Rule:** Initialize normally unless measurement shows lazy init helps or it is needed to break an initialization circularity.

| Case | Idiom |
|---|---|
| Default | `private final FieldType field = computeFieldValue();` |
| Break initialization circularity | synchronized accessor |
| Static field, performance | lazy initialization holder class |
| Instance field, performance | double-check idiom (volatile field) |
| Repeated initialization acceptable | single-check idiom |

```java
private static class FieldHolder { static final FieldType field = computeFieldValue(); }   // runs on first use of FieldHolder
private static FieldType getField() { return FieldHolder.field; }                          // no sync, no extra cost

private volatile FieldType field;
private FieldType getField() {
    FieldType result = field;                 // local: one volatile read (~1.4x faster)
    if (result == null) {                     // check 1, no lock
        synchronized (this) { if (field == null) field = result = computeFieldValue(); }   // check 2, locked
    }
    return result;
}
```
Single-check drops the second check (still `volatile`, may initialize more than once). For a primitive other than `long`/`double` where each thread may recompute once, even `volatile` can go (racy single-check, as `String` caches `hashCode`); compare to 0 instead of null. The book calls this an exotic technique.

**Internals:** the holder class relies on class initialization (JLS 12.4): the JVM keeps an initialization lock per class; the first thread runs `<clinit>`, others wait, then all see the value (happens-before). Once initialized, the JIT drops the check; access is a plain field read. Why double-check needs `volatile`: `field = new Foo()` = allocate, run constructor, assign reference; without `volatile` the JIT/CPU may publish the reference before constructor writes finish, so another thread passes check 1 and gets a half-built object. A `volatile` write happens-before a later `volatile` read, so a thread seeing non-null sees the full object. Circular class initialization (`<clinit>` of A touches B, B touches A on another thread) deadlocks at startup.
```java
private RuleSet rules;   // Bad: missing volatile in double-check
// Good: normal init in the constructor (simple, safe, failures surface at startup)
public PricingEngine(RuleLoader loader) { this.rules = loader.load(); }
// If lazy is truly needed: one reviewed reusable helper instead of hand-written DCL
public final class Lazy<T> implements Supplier<T> {
    private final Supplier<? extends T> init;  private volatile T value;
    public T get() { T result = value; if (result == null) { synchronized (this) { result = value; if (result == null) value = result = Objects.requireNonNull(init.get()); } } return result; }
}
private final Lazy<RuleSet> rules = new Lazy<>(RuleLoader::load);
```
**Pitfalls:** after moving a cluster to ARM, a service threw NPE inside an "initialized" config object: handwritten DCL without `volatile` (x86's stronger memory model hid it). Do not use DCL for static fields (holder class is better). Lazily initializing a field that is always used only adds cost.
**Java 10-21:** JDK 25 `StableValue` (preview, JEP 502): assigned once, treated as a constant by the JIT; API may still change, do not use in production until final. Spring's `@Lazy` handles lazy bean init safely.

## Item 84: Don't depend on the thread scheduler
**Rule:** Keep the number of runnable threads close to the number of CPUs. Do not use `Thread.yield` or priorities to fix a broken program.

```java
public void await() { while (true) { synchronized (this) { if (count == 0) return; } } }   // busy-wait: ~10x slower than CountDownLatch with 1000 threads
CountDownLatch latch = new CountDownLatch(n);  latch.await();                              // block on a synchronization primitive
```
Scheduler policies differ between OSes and JVMs, so dependence is not portable. Each thread should do useful work then wait. `Thread.yield` has no testable semantics; priorities are the least portable feature. If a program needs `yield` or priority to be correct, the design is wrong. Runnable threads differ from total threads (waiting threads do not count): keep runnable low via sensible pool sizes and short, but not too short, tasks.

**Internals:** HotSpot platform threads are OS threads (1:1); the OS scheduler decides. `Thread.yield()` is only a hint (often `sched_yield` on Linux; the kernel may re-run the same thread). Java priorities are ignored by default on Linux, mapped to OS priorities on Windows. Busy-wait in a container eats the cgroup CPU quota and throttles useful threads. Proper blocking (park, I/O, await) removes the thread from the runnable queue; with virtual threads it is even cheaper (unmount, carrier runs other work).
```java
while (!jobRepository.isDone(jobId)) Thread.yield();           // Bad: 100% CPU, hammers the DB
ScheduledFuture<?> poller = scheduler.scheduleWithFixedDelay(() -> { if (jobRepository.isDone(jobId)) done.complete(null); }, 0, 500, TimeUnit.MILLISECONDS);
try { done.get(5, TimeUnit.MINUTES); } finally { poller.cancel(false); }     // Good: paced + bounded
// Best: be notified instead of polling
public CompletableFuture<JobResult> awaitJob(JobId id) {
    CompletableFuture<JobResult> f = new CompletableFuture<>();
    pending.put(id, f);                                         // ConcurrentHashMap
    return f.orTimeout(5, TimeUnit.MINUTES).whenComplete((r, ex) -> pending.remove(id));
}
@KafkaListener(topics = "job-completed")
void onCompleted(JobCompleted evt) { CompletableFuture<JobResult> f = pending.get(evt.jobId()); if (f != null) f.complete(evt.result()); }   // idempotent
```
**Pitfalls:** a 2-CPU pod was throttled constantly, health checks timed out and Kubernetes restarted it: 4 threads spun in `while (!ready) Thread.yield();` waiting for a cache load (invisible on a 16-core laptop). Fix: `CountDownLatch`, readiness probe reports ready only when the latch reaches 0.
**Senior view:** CPU-bound pool size ~ CPU count (or +1); I/O-bound needs more: `CPUs * target utilization * (1 + wait time / compute time)` (Java Concurrency in Practice). In containers verify `Runtime.availableProcessors()` honors cgroup limits.

## Solution Architect takeaways: Chapter 11
- **Conventions:** one documented concurrency policy per service (which executors, sizes, queue types, rejection policy, timeouts); no scattered executors. Ban `new Thread(...)` and `Executors.newCachedThreadPool()` in business code; platform pools need bounded queues and clear thread names. Bulkhead per external dependency (DB, payment, search) via separate pool or `Semaphore`. Every network call has connect and read timeouts; every `Future.get`/await in a request path has a timeout. No blocking work in `ForkJoinPool.commonPool()`: always pass an executor to `CompletableFuture.*Async`. Virtual threads (Java 21+) for I/O-bound concurrent requests, never pooled, not for CPU-heavy work; before JDK 24 audit `synchronized` around I/O (pinning; use `-Djdk.tracePinnedThreads` on JDK 21-23). Shared data immutable by default (records, `List.copyOf`); if mutable, annotate `@ThreadSafe`/`@NotThreadSafe` and `@GuardedBy`. Message handlers (Kafka, SQS) must be idempotent (idempotency key or DB unique constraint, not JVM locks, since there are many instances). Ordered shutdown: `shutdown()`, bounded wait, `shutdownNow()`; tasks must respond to interrupt. Measure queue size, active threads, rejected tasks, queue wait time.
- **Trade-offs:** `synchronized` (short simple blocks) vs `ReentrantLock` (`tryLock` with timeout, interruptible, multiple `Condition`s; easy to forget `unlock` in `finally`); `volatile` (flags, immutable references) vs Atomic (counters, single-variable CAS) vs lock (invariant over several fields); `AtomicLong` vs `LongAdder` (write-heavy metrics counters; not for exact instant values); platform pool (CPU-heavy, hard limits) vs virtual threads (many blocking I/O requests); `CompletableFuture` (existing async pipelines, small fan-out; nested chains are hard to debug) vs blocking code on virtual threads (readable sequential code on Java 21+); `ConcurrentHashMap` nearly always over `synchronizedMap`; JVM locks only for single-process state, DB unique constraints/optimistic locking for multiple instances.
- **ADR candidates:** (1) Java 21+ virtual threads for I/O request handling (prefer JDK 24+ for pinning), a `Semaphore` bulkhead and mandatory timeout per dependency, CPU-heavy work on bounded `ThreadPoolExecutor` with `CallerRunsPolicy` or 503, ban `newCachedThreadPool`/`new Thread` through static analysis; load-test virtual threads (`ThreadLocal` caches may use much memory with millions of virtual threads). (2) De-duplication at the data layer: idempotency keys stored in the same transaction, unique constraints, optimistic locking with a version column; JVM locks only for process-local state; needs a cleanup policy for idempotency keys.
- **Review checklist:** mutable shared fields synchronized on both read and write (or suitable `volatile`/Atomic); no `count++` on `volatile`; no listener/callback/heavy logging/I/O inside `synchronized`; no `new Thread`/`newCachedThreadPool`; executors named, bounded, with rejection policy and shut down at app stop; `submit` results read or tasks log their own exceptions; `InterruptedException` not swallowed; `wait` always in a `while`, prefer `java.util.concurrent`; check-then-act on maps via `computeIfAbsent`/`merge`/`putIfAbsent` (mapping function no network, no map modification); DCL has `volatile`, static fields use a holder class; no busy-wait, `Thread.yield`, `setPriority`; public classes document thread-safety, locks are `private final` objects; every wait in a request path has a timeout; virtual threads on JDK 21-23 do not block long on I/O inside `synchronized`.
- **Detection:** SpotBugs `IS2_INCONSISTENT_SYNC`, `DC_DOUBLECHECK`, `WA_NOT_IN_LOOP`, `SWL_SLEEP_WITH_LOCK_HELD`; Error Prone `GuardedBy`, `DoubleCheckedLocking`, `WaitNotInLoop`, `FutureReturnValueIgnored`, `SynchronizeOnNonFinalField`; Sonar `java:S2142`; ArchUnit rules forbidding `new Thread`/`newCachedThreadPool` outside the config package; JFR event `jdk.VirtualThreadPinned` and `-Djdk.tracePinnedThreads=full`; `jstack`/`jcmd Thread.print` ("Found one Java-level deadlock") and `ThreadMXBean.findDeadlockedThreads` in a health check.
