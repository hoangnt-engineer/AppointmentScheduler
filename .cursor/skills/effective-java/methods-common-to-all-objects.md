# Methods Common to All Objects (Items 10-14)

`equals`, `hashCode`, `toString`, `clone`, `compareTo` have formal contracts. Breaking them makes `HashMap`, `HashSet`, `TreeSet` misbehave without any error.

## Item 10: Obey the general contract when overriding equals
**Rule:** Override `equals` only for value classes needing logical comparison, and then obey the contract.

**Do NOT override when:** each instance is inherently unique (`Thread`); nobody needs logical comparison (`Pattern`); superclass `equals` already fits (`AbstractSet`, `AbstractList`); class is private/package-private and `equals` is never called; instance-controlled class (enum).

**Contract (equivalence relation):**

| Property | Meaning | Typical violation |
|---|---|---|
| Reflexive | `x.equals(x)` | rare |
| Symmetric | `x.equals(y)` iff `y.equals(x)` | `CaseInsensitiveString.equals(String)` true, `String.equals(cis)` false |
| Transitive | x=y, y=z => x=z | `ColorPoint extends Point` adding color |
| Consistent | repeated calls agree | `java.net.URL` compares resolved IPs over the network (use `URI` as keys) |
| Non-null | `x.equals(null)` is false | `instanceof` handles it |

**Key theorem:** you cannot extend an instantiable class, add a value component, and preserve the `equals` contract. `instanceof` breaks symmetry or transitivity; `getClass()` breaks Liskov (`CounterPoint` not found in `Set<Point>`). Use composition with a view method (`asPoint()`). `java.sql.Timestamp extends Date` is a JDK mistake. Asymmetric `equals` makes `contains` results implementation-dependent.

**Recipe:**
```java
@Override public boolean equals(Object o) {
    if (o == this) return true;
    if (!(o instanceof PhoneNumber)) return false;   // also handles null
    PhoneNumber pn = (PhoneNumber) o;
    return pn.lineNum == lineNum && pn.prefix == prefix && pn.areaCode == areaCode;
}
```
- Primitives (except float/double): `==`; float/double: `Float.compare`/`Double.compare` (NaN, -0.0); nullable refs: `Objects.equals`; arrays: `Arrays.equals`.
- Compare cheap/most-likely-different fields first; skip derived fields; do not be "too clever" (symlink equals target).
- Unit-test symmetry, transitivity, consistency; use `EqualsVerifier.forClass(Money.class).verify()`.

**Pitfalls:** `public boolean equals(MyClass o)` is an overload, not an override: always `@Override` (Item 40) and override `hashCode` too (Item 11). `BigDecimal.equals` compares scale (`1.0 != 1.00`): normalize scale or use `compareTo`. JPA entity `equals` on `id` (null before save, set after) changes identity inside a `HashSet`: use an immutable business key or fixed `hashCode`.
**Java 10-21:** records generate `equals/hashCode/toString` from components (normalize in compact constructor). Pattern matching (16): `if (!(o instanceof PhoneNumber pn)) return false;`. Records compare array components by reference: override with `Arrays.equals`/`Arrays.hashCode` or use `List`.

## Item 11: Always override hashCode when you override equals
**Rule:** Equal objects must have equal hash codes.

**Why:** `HashMap` picks a bucket by `hashCode`, then uses `equals` inside it. Equal objects with different hashes land in different buckets: `m.get(new PhoneNumber(707, 867, 5309))` returns `null`.

**Contract:** stable across calls while equals-relevant state is unchanged; equal => same hash; unequal need not differ (but should, for performance). `return 42;` is legal but degrades the table to a list.

**Internals:** `HashMap` spreads `h ^ (h >>> 16)`, index `(n-1) & hash`, compares stored hash first, calls `equals` only on hash match. Since Java 8, buckets with 8+ nodes (table >= 64) become red-black trees (worst case O(log n), uses `Comparable` order if present). Default `Object.hashCode` is an identity hash.

```java
@Override public int hashCode() {
    int result = Short.hashCode(areaCode);
    result = 31 * result + Short.hashCode(prefix);
    result = 31 * result + Short.hashCode(lineNum);
    return result;
}
// one-liner, slower (varargs array + boxing): Objects.hash(lineNum, prefix, areaCode)
```
- 31 is an odd prime (`31 * i == (i << 5) - i`); multiplication makes the result order-dependent.
- Immutable class with costly hash: cache in a field (lazy: `int h = hash; if (h == 0) {...}`; mind thread-safety, Item 83).
- Never drop significant fields for speed; do not document the exact hash value; exclude fields not used by `equals`.

**Pitfalls:** missing `hashCode` after refactor means ~0% cache hit and growing heap (SpotBugs `HE_EQUALS_NO_HASHCODE`, Error Prone `EqualsHashCode`). Mutating a field used in the hash of an object inside a `HashSet` loses it. For distributed keys (Kafka partition, sharding) identity hash and `Enum.hashCode` differ per JVM: use stable values (`name()`, id).
**Java 10-21:** record `hashCode` formula is unspecified: do not rely on values. Java 19: `HashMap.newHashMap(int)`.

## Item 12: Always override toString
**Rule:** Every instantiable class should override `toString` unless a superclass already does well.

**Why:** default `PhoneNumber@163b91` (class name + hex identity hash) is useless in logs, debuggers, assertion failures, collection prints (`{Jenny=707-867-5309}` is what you want).
- Return all important information (summarize large objects).
- Decide whether to commit to a format. If yes, document it and provide a static factory to parse; if no, state "format may change". Either way provide accessors for all data in the string, or callers will parse `toString` (hidden API).
- Not needed for static utility classes or most enums; do write it for abstract classes whose subclasses share a representation.

```java
@Override public String toString() { return String.format("%03d-%03d-%04d", areaCode, prefix, lineNum); }
```
**Pitfalls:** leaking secrets/PII into logs (Lombok `@Data`/`@ToString` on DTOs, `log.warn("Payment failed: {}", request)`); bidirectional JPA associations recurse to `StackOverflowError` or trigger lazy loading. Use `log.debug("order {}", order)` (placeholder, `toString` only if enabled) not string concatenation. Never parse `toString`.
```java
public record Secret(String value) { @Override public String toString() { return "***"; } }
```
**Java 10-21:** records generate `Name[x=1, y=2]` (exact format not specified; override if it holds sensitive data; do not parse).

## Item 13: Override clone judiciously
**Rule:** New classes should not implement `Cloneable`. Use a copy constructor or copy factory.

**Why:** `Cloneable` is broken: no `clone` method in the interface, `Object.clone` is protected, it changes superclass behavior, creates objects without constructors (skipping validation), and the contract is loose. `Object.clone()` is native, bit-copies fields (shallow: mutable fields shared) and conflicts with `final` fields referencing mutable objects. Array `clone()` is the one reasonable use (public, correctly typed, still shallow for elements).
```java
@Override public Stack clone() {
    try {
        Stack result = (Stack) super.clone();
        result.elements = elements.clone();   // deep-copy mutable state
        return result;
    } catch (CloneNotSupportedException e) { throw new AssertionError(); }
}
// Better
public Yum(Yum yum) { ... }
public static Yum newInstance(Yum yum) { ... }   // conversion constructor: new TreeSet<>(hashSet)
```
**Pitfalls:** `super.clone()` only: copy shares collections with original (price-table "duplicate" altered the live one); recursive deep copy of long linked lists overflows the stack (iterate); never call overridable methods in `clone`; thread-safe classes need synchronized `clone`; immutable classes never need `clone`; classes designed for inheritance should not implement `Cloneable` (can throw `CloneNotSupportedException` to block subclasses).
**Java 10-21:** `List.copyOf`, `Set.copyOf`, `Map.copyOf` (10) are defensive-copy factories; records are immutable so no `clone`. Avoid deep copy via serialization (slow, Item 85 risks).

## Item 14: Consider implementing Comparable
**Rule:** Value classes with an obvious natural order (alphabetical, numeric, temporal) should implement `Comparable<T>`.

**Contract:** `sgn(x.compareTo(y)) == -sgn(y.compareTo(x))`; transitive; `x.compareTo(y)==0` means same sign vs any `z`. Strongly recommended: `compareTo == 0` iff `equals`; otherwise document "natural ordering inconsistent with equals". Example: `BigDecimal("1.0")` vs `("1.00")`: `HashSet` holds 2, `TreeSet` holds 1 (`TreeSet`/`TreeMap` use `compareTo`, never `equals`).

**Why not subtract:** `Integer.MIN_VALUE - 1` overflows positive. Use `Integer.compare`/`Double.compare`, never `<`/`>` or subtraction; `(int)(long - long)` also flips sign.
```java
private static final Comparator<PhoneNumber> COMPARATOR =
    comparingInt((PhoneNumber pn) -> pn.areaCode).thenComparingInt(pn -> pn.prefix).thenComparingInt(pn -> pn.lineNum);
public int compareTo(PhoneNumber pn) { return COMPARATOR.compare(this, pn); }
```
- Compare most significant field first, stop at first nonzero result. Comparator builders are ~10% slower in the book's benchmark. Other orders: pass a `Comparator` (e.g. `String.CASE_INSENSITIVE_ORDER`).
- Add a unique tiebreak key for a stable order consistent with `equals`.

**Pitfalls:** `(a, b) -> a.priority() > b.priority() ? 1 : -1` never returns 0 and breaks symmetry: `TimSort` throws "Comparison method violates its general contract!" only for some inputs (random in production). `TreeSet`/`TreeMap` with a comparator over a subset of fields silently drops "duplicates".
**Java 10-21:** `Comparator.comparing(Person::lastName).thenComparing(Person::firstName)`, `nullsFirst`/`nullsLast`. Java 21 `SequencedCollection`: `TreeSet`/`LinkedHashSet` get `getFirst()`, `getLast()`, `reversed()`. Locale-aware sorting (Vietnamese): `Collator.getInstance(Locale.of("vi"))` (`Locale.of` since 19).

## Solution Architect takeaways: Chapter 3
- **Conventions:** new value classes are records; never `equals` without `hashCode` (same field set); hand-written `equals` needs `EqualsVerifier`; no extending concrete classes to add value fields (composition); JPA entities: `equals/hashCode` by immutable business key or id with class-constant hash, ban Lombok `@Data`/default `@EqualsAndHashCode` on entities; map/cache/set keys immutable; DTO/entity `toString` must not leak secrets or traverse lazy relations; no `Cloneable` in new code; comparators via `Comparator.comparing...`, no subtraction, consistent with `equals` for `TreeSet`/`TreeMap`; normalize `BigDecimal` scale at creation or store minor units.
- **Trade-offs:** record (least code and bugs; changing components changes `equals` and API; not for arrays/partial comparison/JPA entities); hand-written (flexible, easy to forget new fields); Lombok `@EqualsAndHashCode` (fast, hides logic, may include mutable/lazy fields); identity equals (safe default for entities/services, not usable as content key); copy constructor/factory (explicit; decide copy depth); `Comparable` (one obvious order, hard to change) vs separate `Comparator` (per use case).
- **ADR candidates:** value objects are records, `EqualsVerifier` mandatory, shared JPA equals template, Error Prone `EqualsHashCode` and SpotBugs `HE_EQUALS_NO_HASHCODE` fail the build; sensitive data wrapped in `Secret` (`toString` returns `***`), logger placeholders, log-masking filter as second layer.
- **Review checklist:** `equals(Object)` with `@Override`; `hashCode` with same fields; float/double via `compare`, nullable via `Objects.equals`; subclass adding value field; `getClass()` without reason; mutable key fields; record with array component; `BigDecimal.equals` meaning "same value"; `toString` leaking secrets/lazy relations; string concatenation in logs; code parsing `toString`; new `Cloneable`; comparator using subtraction, long-to-int cast, or never returning 0; `TreeSet` comparator inconsistent with `equals`.
- **Detection:** SpotBugs `HE_EQUALS_NO_HASHCODE`, Error Prone `EqualsHashCode`/`MissingOverride`/`ReferenceEquality`/`BoxedPrimitiveEquality`, Sonar `java:S1206`/`java:S2160`, secret scanning of logs, ArchUnit (DTO sensitive fields override `toString`, keys are records/final fields, ban `Cloneable`), property tests for comparator symmetry/transitivity.
