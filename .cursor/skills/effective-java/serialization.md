# Serialization (Items 85-90)

Java serialization is a huge attack surface. Top advice: do not use it in new systems. The other items are for legacy code that must keep it.

## Item 85: Prefer alternatives to Java serialization
**Rule:** Do not use Java serialization in new systems. Never deserialize untrusted data.

`readObject` is a "magic constructor" that can instantiate almost any `Serializable` class on the classpath. A *gadget* is a method that runs during deserialization and does something dangerous; gadget chains allow arbitrary code execution (the 2016 ransomware attack on San Francisco's Muni). Gadgets exist in the JDK, third-party libraries (Apache Commons Collections), and your own code. RMI, JMX, JMS use serialization implicitly.
```java
// Deserialization bomb: 201 nested HashSets, ~5.7 KB, forces ~2^100 hashCode calls
Set<Object> root = new HashSet<>(); Set<Object> s1 = root; Set<Object> s2 = new HashSet<>();
for (int i = 0; i < 100; i++) {
    Set<Object> t1 = new HashSet<>(), t2 = new HashSet<>();
    t1.add("foo"); s1.add(t1); s1.add(t2); s2.add(t1); s2.add(t2);
    s1 = t1; s2 = t2;
}
```
Few objects and bounded depth, so filters do not detect it.
- Alternatives: JSON (text, human-readable) or Protocol Buffers (binary, schema, much more efficient).
- If unavoidable: `ObjectInputFilter` (Java 9, backported to 8) with an allowlist, not a blocklist (blocklists only stop known threats).
- Legacy systems: seriously consider migration.

**Internals:** the stream carries class names. For each object `ObjectInputStream` reads a class descriptor (name, `serialVersionUID`, fields) and calls `resolveClass` to load that class from the classpath: the sender picks the class, not you. Objects are created without their own constructor: the JVM allocates an instance and runs only the no-arg constructor of the nearest non-serializable superclass (usually `Object`), so your invariant checks do not run. Then, per class in the hierarchy, top-down: the class's `readObject` if present (else default field read), then `readResolve`. `HashMap`/`HashSet` call `hashCode` of every key in `readObject`. Gadget chain: attacker chains classes already on the classpath (A's `readObject` calls `hashCode`, B's `hashCode` calls a method of C, ... reflection or `Runtime.exec`). `ObjectInputFilter` is consulted for every class descriptor, array (length), and checks graph depth, reference count, bytes; rejection throws `InvalidClassException` before the object is created.
```java
Map<String, CacheEntry> entries = (Map<String, CacheEntry>) in.readObject();   // Bad: cast happens after gadgets already ran
// Legacy-only: allowlist + resource limits
ObjectInputFilter filter = ObjectInputFilter.Config.createFilter(
    "com.acme.cache.CacheEntry;java.util.HashMap;java.lang.String;java.time.*;maxdepth=5;maxrefs=10000;maxbytes=1048576;maxarray=10000;!*");
in.setObjectInputFilter(filter);
// Best: plain data format with schema; mapper only creates declared types
public record CacheEntryDto(String key, String value, Instant expiresAt) {}
@PostMapping(value = "/internal/cache/import", consumes = "application/json")
public void importCache(@RequestBody @Valid List<CacheEntryDto> entries) { ... }
// Jackson: no default typing; for polymorphism use @JsonTypeInfo(use = NAME) + closed @JsonSubTypes
```
**Pitfalls:** a rogue process ran under an internal service's user: an "internal" admin endpoint accepted Java objects over HTTP and an old collections library with a published gadget was on the classpath; the internal network was already compromised. Fix: remove the endpoint, JSON with record DTOs, JVM-wide `jdk.serialFilter` allowlist, scan dependencies. A cast after `readObject` protects nothing. "Internal endpoint" is not a trust boundary. JSON is dangerous too with polymorphic typing by class name (Jackson default typing).
**Java 10-21:** JEP 290 (filters), JEP 415 (Java 17: context-specific filter factory, JVM-wide `jdk.serialFilter`). Jackson/Gson need strict polymorphic typing config. RMI Activation removed in Java 17. Records (16) serialize through the canonical constructor, safer than ordinary classes.

## Item 86: Implement Serializable with great caution
**Rule:** Make a class serializable only when really needed. Classes designed for inheritance and interfaces should rarely be serializable.

Costs:
| Cost | Detail |
|---|---|
| 1. Serialized form becomes API | Supported forever; the default form turns private fields into API and breaks information hiding |
| `serialVersionUID` | If undeclared it is computed (SHA-1 of class structure); add one method and the UID changes, old data throws `InvalidClassException` |
| 2. More bugs and vulnerabilities | Deserialization is a hidden constructor that must maintain every invariant (Item 88) |
| 3. Testing burden | classes x versions, both directions |

Value classes (`BigInteger`, `Instant`) and collections should be serializable; active entities (thread pools) rarely. Inner (non-static) classes should not be: synthetic fields make the form undefined.
- You can change internal representation but keep the old form with `ObjectOutputStream.putFields`/`ObjectInputStream.readFields`, but it is hard and leaves ugly code.
- Reasonable exception: framework-mandated `Serializable` (`Throwable` for RMI, `Component` for GUI persistence).
- Serializable + extensible class with invariants: block finalizer attack with a `final` `finalize`; add `readObjectNoData` throwing `InvalidObjectException` if default field values would break invariants.
- Extensible non-serializable class: a serializable subclass needs an accessible no-arg constructor in the superclass; otherwise the subclass must use a serialization proxy (Item 90).

**Internals:** undeclared UID = first 8 bytes of SHA-1 over class name, modifiers, interfaces, fields (except private static and private transient), constructors and non-private methods. Compiler-generated synthetic members (lambdas, inner classes) also affect it, so even a different compiler can change it. On read, the stream UID is compared to the loaded class's; mismatch throws `InvalidClassException: local class incompatible` even if the data would be readable. With a fixed UID: added field -> old data gets the default; removed field -> extra data ignored; changed field type or hierarchy -> incompatible. `serialver` prints the current UID (to re-declare it for old classes).
```java
public class UserSession implements Serializable {        // Bad: no UID; JPA entity drags a lazy-proxy graph; anonymous inner class
    private User user;
    private final Listener onExpire = new Listener() { ... };
}
public final class UserSession implements Serializable {  // Good
    private static final long serialVersionUID = 1L;       // fixed; change deliberately
    private final long userId;  private final Set<String> roles;
    private transient Listener onExpire;                    // rebuilt after read
}
// Best: not Serializable. Store versioned JSON
public record SessionData(int schemaVersion, long userId, Set<String> roles, Instant expiresAt) { public SessionData { roles = Set.copyOf(roles); } }
```
**Pitfalls:** after a rolling deploy some users were logged out and logs filled with `InvalidClassException ... local class incompatible`: sessions Java-serialized into a distributed cache, no `serialVersionUID`, and the new version only added a utility method. Short-term: declare the UID with the old value from `serialver`; long-term: JSON with a version field. Review question: does this data outlive a deploy, does it cross a trust boundary? If yes choose a schema format; Java serialization only if both ends always have the same version and the data is fully trusted.

## Item 87: Consider using a custom serialized form
**Rule:** Accept the default form only if it matches what you would design (logical data = physical data). Always declare `serialVersionUID`.

The default form snapshots the internal structure; a custom form writes only the meaning of the data. Default is fine for `Name` (three `String` fields). It is bad for `StringList` (doubly linked list): ties API to internal `Entry`, bloated, slow, stack overflow at ~1,000-1,800 elements.
```java
public final class StringList implements Serializable {
    private transient int size = 0;
    private transient Entry head = null;
    private static final long serialVersionUID = 93248094385L;
    private void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();                 // always call, even if every field is transient
        s.writeInt(size);
        for (Entry e = head; e != null; e = e.next) s.writeObject(e.data);
    }
    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        int numElements = s.readInt();
        for (int i = 0; i < numElements; i++) add((String) s.readObject());
    }
}   // half the size, twice as fast
```
Even with the default form you still need a `readObject` that checks invariants and makes defensive copies if the class has constraints (e.g. `Name` needs non-null `lastName`). Call `defaultWriteObject`/`defaultReadObject` so adding non-transient fields later stays two-way compatible. A hash table with the default form is wrong: bucket position depends on `hashCode`, which can differ between runs. Mark every field not part of logical state `transient` (they get default values on read). Apply the same synchronization to `writeObject` as other methods that read the whole state.

**Internals:** the default form writes recursively: for each reference field `ObjectOutputStream` calls `writeObject` on it, so an N-element linked list means N nested calls and deep stacks -> `StackOverflowError`. It writes the whole structure (each `Entry` carries `next`, `previous`, class descriptor; handles avoid rewriting seen objects but graph traversal still costs). A custom form writes the count then each string in a flat loop. `transient` fields come back as 0/false/null because the class constructor does not run: reassign in `readObject` or init lazily.
```java
// Bad: default form of linked structure (deep graph -> StackOverflowError), cachedHash written (wrong on another JVM)
// Good: transient structure + custom writeObject writing the logical list of stops + readObject with size sanity check
if (n < 0 || n > MAX_STOPS) throw new InvalidObjectException("bad size " + n);
// Best: record; form = components, deserialization always via canonical constructor
public record Route(List<Stop> stops) implements Serializable { public Route { if (stops.size() > MAX_STOPS) throw new IllegalArgumentException("too many stops"); stops = List.copyOf(stops); } }
```
**Pitfalls:** an export job ran fine for months then died with `StackOverflowError` for a customer with a larger list (custom linked-list class with default form, recursive per node). Raising `-Xss` only postpones it. Fix: flat custom form via `writeObject`, then a record with `List`.
**Java 10-21:** records serialize only via components + canonical constructor; `writeObject`/`readObject` are ignored. Records are the safest serializable type.

## Item 88: Write readObject methods defensively
**Rule:** Treat `readObject` like a public constructor taking a byte array: defensively copy mutable components, then validate invariants.

The byte stream may be hand-crafted. Just adding `implements Serializable` to `Period` breaks it: an attacker edits the stream to make `end` precede `start`. Validation alone is not enough: the `MutablePeriod` attack appends back-references to the private `Date` fields so the attacker holds and mutates them after deserialization.
```java
// Insufficient: check only
private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
    s.defaultReadObject();
    if (start.compareTo(end) > 0) throw new InvalidObjectException(start + " after " + end);
}
// Copy first, validate after
private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
    s.defaultReadObject();
    start = new Date(start.getTime());      // fields can no longer be final: smaller cost
    end = new Date(end.getTime());
    if (start.compareTo(end) > 0) throw new InvalidObjectException(start + " after " + end);
}
```
Test: would you add a public constructor taking all non-transient fields with no checks? If not, you need a full `readObject`, or better a serialization proxy (Item 90). Never call overridable methods in `readObject`. Do not use `clone` for the defensive copy (attacker may supply a malicious `Date` subclass). To validate a whole graph after reading, use `ObjectInputValidation`.

**Internals:** each written object gets a handle number; a repeated object is written as `TC_REFERENCE` + handle (that is how shared references are preserved). `MutablePeriod` writes a valid `Period`, then appends two back-reference records pointing at the handles of its inner `Date`s; `readObject` returns the same `Date` objects to the attacker, who calls `setYear` after validation, breaking "start before end" on a supposedly immutable object.
```java
protected void validate() { ... }      // Bad: overridable method called from readObject; mutable Date/List kept without copy
checkIn = new Date(checkIn.getTime());  checkOut = new Date(checkOut.getTime());   // Good: copy first
guests = List.copyOf(guests);                                                      // immutable, rejects nulls
if (checkIn.after(checkOut)) throw new InvalidObjectException("checkIn after checkOut");   // validate after
// Best: immutable java.time types + record: nothing left to copy, canonical constructor validates every entry path
public record Booking(LocalDate checkIn, LocalDate checkOut, List<String> guests) implements Serializable {
    public Booking { if (checkIn.isAfter(checkOut)) throw new IllegalArgumentException("checkIn after checkOut"); guests = List.copyOf(guests); }
}
```
**Pitfalls:** validate-then-copy: attacker swaps the value between the two steps (TOCTOU). Throwing `IllegalStateException` instead of `InvalidObjectException` makes callers unable to tell corrupt data from logic bugs.
**Java 10-21:** `java.time` (immutable, Java 8) removes the need for defensive copies; records (16) skip `readObject` and always go through the canonical constructor.

## Item 89: For instance control, prefer enum types to readResolve
**Rule:** A serializable singleton should be a single-element `enum`. Use `readResolve` only if the instance set is not known at compile time.

Every deserialization yields a new object, even for a singleton. `readResolve` swaps it for the real instance, but with a loophole: all reference fields must be `transient`, otherwise the "stealer" attack works: the stream replaces a non-transient field with an `ElvisStealer` whose `readResolve` runs before the outer `readResolve` and saves the unresolved `Elvis` in a static field, giving the attacker a second instance.
```java
public enum Elvis {
    INSTANCE;
    private String[] favoriteSongs = { "Hound Dog", "Heartbreak Hotel" };   // language-guaranteed
}
```
A non-final class with protected/public `readResolve`: a subclass that does not override it deserializes as the superclass instance -> `ClassCastException`.

**Internals:** read order: create an empty instance, read each field (recursively reading and `readResolve`-ing child objects), finally call the outer `readResolve`. The stealer exploits that order (a stealer field with a back-handle to the `Elvis` being read; its `readResolve` runs first). Enums are special-cased: the stream writes only the constant's name (`TC_ENUM` + name); reading calls `Enum.valueOf`; enum fields are not written and custom `readObject`/`readResolve` are ignored: no way to make a second instance.
```java
public final class FeatureRegistry implements Serializable {
    public static final FeatureRegistry INSTANCE = new FeatureRegistry();
    private transient Map<String, Boolean> flags = new ConcurrentHashMap<>();   // transient blocks the stealer (Bad version: non-transient, no readResolve)
    private FeatureRegistry() {}
    private Object readResolve() { return INSTANCE; }                            // private, class final
}
public enum FeatureRegistry { INSTANCE; private final Map<String, Boolean> flags = new ConcurrentHashMap<>(); public boolean isOn(String f) { return flags.getOrDefault(f, false); } }
// Even better with DI: a singleton bean, not serialized at all
```
**Pitfalls:** an old web app showed feature flags still off for some requests: a "singleton" lived in the HTTP session replicated by Java serialization; each read created a copy that never saw updates. Do not put singletons in sessions; store ids or plain data and use an enum or bean.
**Java 10-21:** for a closed, known instance set prefer a sealed interface (17) with records or enums. Spring/CDI apps rarely need a hand-written singleton.

## Item 90: Consider serialization proxies instead of serialized instances
**Rule:** For classes clients cannot extend, serialize a small proxy holding the logical state and rebuild the real object through the public API on read.

The proxy is a private static nested class with exactly one constructor taking the enclosing class; it only copies data (no validation or defensive copy needed). Both classes implement `Serializable`.
```java
public final class Period implements Serializable {
    private final Date start, end;   // can stay final
    private static class SerializationProxy implements Serializable {
        private final Date start, end;
        SerializationProxy(Period p) { this.start = p.start; this.end = p.end; }
        private static final long serialVersionUID = 234098243823485285L;
        private Object readResolve() { return new Period(start, end); }       // via public constructor
    }
    private Object writeReplace() { return new SerializationProxy(this); }
    private void readObject(ObjectInputStream s) throws InvalidObjectException { throw new InvalidObjectException("Proxy required"); }   // blocks forged outer-class streams
}
```
- Blocks both forged streams and theft of internal fields; the invariant is enforced by your constructor, fields stay `final`.
- Stronger than defensive copying: the returned instance may be a different class (`EnumSet` uses a proxy to deserialize as `RegularEnumSet` or `JumboEnumSet` by current enum size; the book's 60-element enum + 5 added constants -> `JumboEnumSet`; the proxy stores element type + element array and calls `EnumSet.noneOf` and `add`).
- Limits: not usable for classes clients can extend; some cyclic graphs (calling methods on the object from the proxy's `readResolve` throws `ClassCastException` since only the proxy exists then). About 14% slower than defensive copying.

**Internals:** on write, `ObjectOutputStream` sees `writeReplace`, calls it, and writes the returned proxy instead of `Period` (the stream contains only the proxy's class descriptor). On read the proxy is created normally (its default form is the best form for `Period`), then its `readResolve` runs and the returned `Period` (built via a public constructor) replaces it. A stream forging `Period` directly hits `readObject`, which always throws. No handle to the real `Period`'s internal fields exists in the stream, so `MutablePeriod`-style attacks have nothing to point at.
```java
// Bad: default form, no readObject: forged stream gives a Period with end before start
// OK: defensive readObject (Item 88), fields must be non-final
// Best (Java 16+): record: proxy is built into the language, no writeReplace/readResolve
public record Period(Instant start, Instant end) implements Serializable { public Period { if (start.isAfter(end)) throw new IllegalArgumentException(start + " after " + end); } }
```
**Senior view:** a proxy is a way to separate "data format" from "runtime class": it is effectively a versioned DTO, and the easiest thing to turn into JSON/Protobuf when leaving Java serialization.
**Java 10-21:** records already do this: the canonical constructor is the only entry on deserialization.

## Solution Architect takeaways: Chapter 12
- **Conventions:** no Java serialization for network data, long-term storage, or any trust boundary. Defaults: JSON for public APIs, Protobuf (or Avro) for internal service messages. Every schema format is versioned and kept in the repo (OpenAPI, `.proto`, Kafka schema registry); schema changes get API-style review. Evolution rules: only add optional fields; never change a field's type or meaning; Protobuf never reuses a deleted field number (mark `reserved`); consumers ignore unknown fields. DTOs are separate records, not JPA entities or domain objects; never serialize entities directly. JSON polymorphism only through closed lists (`@JsonTypeInfo(use = NAME)` + `@JsonSubTypes`, or a sealed interface); ban class-name default typing. Legacy Java serialization: JVM-wide `jdk.serialFilter` allowlist (Java 17+ may use a filter factory) with `maxdepth`, `maxbytes`, `maxrefs`, `maxarray`. Do not expose RMI, remote JMX, or endpoints accepting `application/x-java-serialized-object` to untrusted networks. Classes that must stay `Serializable`: declare `serialVersionUID`, use serialization proxy or record, and test compatibility with sample data of the previous version. Limit payload size at the HTTP/broker layer before parsing.
- **Trade-offs:** JSON (public APIs, easy debug, multi-language; weaker for very high throughput; evolution easy with OpenAPI; secure with polymorphic typing off) vs Protobuf (internal, gRPC, Kafka + registry; compact/fast, evolution via field numbers; not human-readable) vs Avro + schema registry (data pipelines, automatic compatibility checks at publish) vs Java serialization (legacy, same version both ends, fully trusted data only; poor security, evolution tied to internals). Defensive `readObject` < serialization proxy < record in security and maintainability; proxy not usable for extensible classes. Enum for singletons almost always; `readResolve` only for runtime-determined instance sets, never with non-transient fields.
- **ADR candidates:** (1) Phase out Java serialization: enable `jdk.serialFilter` allowlist on all JVMs now; move cache and session to JSON with record DTOs carrying `schemaVersion`; remove endpoints accepting Java objects; add a static-analysis rule blocking new `ObjectInputStream`. Consequence: smaller attack surface and no UID-driven deploy failures; needs cache migration (may expire naturally) and DTO mappers. (2) Kafka events: Protobuf/Avro with schema registry and backward compatibility checks on every topic, version header on events, idempotent consumers tolerant of unknown fields. Consequence: breaking changes blocked at build; adds codegen and a registry to operate.
- **Review checklist:** no new `ObjectInputStream` on network data, user uploads, or broker messages; if unavoidable, an `ObjectInputFilter` allowlist ending in `!*` plus resource limits; `Serializable` classes declare `serialVersionUID`; no serialized inner classes, lambdas, or anonymous classes; non-logical fields are `transient` and re-initialized after read; `readObject` copies defensively first, validates after, throws `InvalidObjectException`; `readObject` calls no overridable method; serializable singleton is an enum (or `readResolve` + all reference fields `transient`); final classes with invariants use a proxy or record; Jackson default typing off, polymorphism via closed subtype list; DTOs separate from entities, no JPA entities or lazy proxies serialized; schema changes only add optional fields, never reuse Protobuf numbers; golden-file tests read previous-version samples for every long-lived format.
- **Detection:** Find Security Bugs `OBJECT_DESERIALIZATION`, Semgrep/CodeQL unsafe-deserialization queries; SpotBugs `SE_NO_SERIALVERSIONID`, `SE_BAD_FIELD`, `SE_INNER_CLASS`; `javac -Xlint:serial`; Sonar `java:S1948`; Jackson `activateDefaultTyping`/`enableDefaultTyping`/`@JsonTypeInfo(use = CLASS)` via Find Security Bugs or custom Semgrep; OWASP Dependency-Check, Snyk, Dependabot for gadget libraries; ArchUnit custom rule for serializable non-enum singletons; `buf breaking` (Protobuf), schema-registry compatibility check, `openapi-diff` for breaking schema changes.
