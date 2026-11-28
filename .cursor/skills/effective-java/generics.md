# Generics (Items 26-33)

Generics move type errors from runtime to compile time. Key ideas: erasure, array vs generic differences, PECS.

Terms: generic type `List<E>`; parameterized type `List<String>`; raw type `List`; unbounded wildcard `List<?>`; bounded `<E extends Number>`, `List<? extends Number>`; recursive bound `<T extends Comparable<T>>`; generic method `static <E> List<E> asList(E[] a)`; type token `String.class`.

Subtyping to remember: `List<String>` is not `List<Object>` (invariance); every parameterized `List<X>` is a `List<?>`; raw `List` accepts all but disables checking.

## Item 26: Don't use raw types
**Rule:** Never use a generic type without type parameters. If you don't care about the element type, use `<?>`.

**Why:** raw types exist only for pre-Java-5 code and switch off compiler checking; errors surface far from the cause.
```java
private final Collection stamps = ...;            // "only Stamps" is just a comment
stamps.add(new Coin(...));                         // vague warning only
Stamp s = (Stamp) i.next();                        // ClassCastException here, far from add
private final Collection<Stamp> stamps = ...;     // stamps.add(new Coin()) is a compile error
```
- `List<String>` is a subtype of raw `List` (passing it to a raw parameter compiles, unsafe) but not of `List<Object>` (safe).
- `Set<?>` differs from raw `Set`: you cannot add anything but `null` to `Collection<?>`.
- Raw types are still required for class literals (`List.class`) and `instanceof`:
```java
if (o instanceof Set) { Set<?> s = (Set<?>) o; }   // cast to wildcard, not raw
```
**Internals:** erasure keeps generics only in the `Signature` attribute; the JVM sees `Ljava/util/List;`. `names.get(0)` compiles to `invokeinterface List.get` + an invisible `checkcast String`; the failure shows at the read site, not the faulty write.
**Pitfalls:** one raw variable disables checking for the whole call chain (`rawList.stream()` returns raw `Stream`). Real incident: raw `Map` cache, legacy job `put` an entity, API cast to DTO: `ClassCastException` only after the nightly job. Enable `-Xlint:rawtypes,unchecked` with `-Werror`.
**Java 10-21:** `if (o instanceof Set<?> s)` (16); record patterns (21) infer generic type arguments (`o instanceof Box<String>(var s)` only if provably safe). Use `Collection<?>` in `instanceof` patterns: `(o instanceof Collection<?> c) ? c.size() : 0`.

## Item 27: Eliminate unchecked warnings
**Rule:** Remove every unchecked warning you can. If you can't but can prove safety, use `@SuppressWarnings("unchecked")` on the smallest scope with a comment explaining why.

**Why:** each warning is a possible `ClassCastException`; tolerated "known safe" warnings hide real ones. Many are trivial: `new HashSet()` -> `new HashSet<>()` (diamond).
```java
public <T> T[] toArray(T[] a) {
    if (a.length < size) {
        // Safe: new array has the same runtime type as a, i.e. T[]
        @SuppressWarnings("unchecked") T[] result = (T[]) Arrays.copyOf(elements, size, a.getClass());
        return result;
    }
    ...
}
```
`@SuppressWarnings` cannot go on a `return` statement: use a local variable. Never on a whole class. If you cannot write the justification comment, it may not be safe.
**Internals:** `(T[]) x` / `(List<String>) obj` target erased types; JVM checks only the raw part. If the assumption is wrong the failure appears later at a compiler-inserted `checkcast`. `@SuppressWarnings` has SOURCE retention: no runtime effect.
**Pitfalls:** class-level `@SuppressWarnings("unchecked")` hid a cast of a JSON `Map` to `Map<String, BigDecimal>` whose values were `Double`. Better: deserialize into a typed record (`objectMapper.readValue(body, PriceTable.class)`), convert instead of cast, build with `javac -Xlint:all -Werror`. Treat each suppression as a proof obligation in review.

## Item 28: Prefer lists to arrays
**Rule:** Prefer `List<E>` to `E[]`. When mixing causes errors or warnings, replace arrays with lists.

| | Array | Generics |
|---|---|---|
| Subtyping | covariant: `Long[]` is `Object[]` | invariant: `List<Long>` is not `List<Object>` |
| Runtime type info | reified (`ArrayStoreException`) | erased (compile-time only) |
| Consequence | runtime-safe, not compile-time safe | the opposite |

```java
Object[] objectArray = new Long[1];
objectArray[0] = "I don't fit in";        // compiles, ArrayStoreException at runtime
List<Object> ol = new ArrayList<Long>();  // compile error: caught early
```
**Why generic arrays are illegal:** `List<String>[] a = new List<String>[1]; Object[] o = a; o[0] = List.of(42); String s = a[0].get(0);` would pass `aastore` (both just `List` at runtime), then `ClassCastException` (heap pollution). Non-reifiable types: `E`, `List<E>`, `List<String>`; only unbounded wildcards like `List<?>` are reifiable.
```java
// Bad: choiceArray = (T[]) choices.toArray();  // unchecked
private final List<T> choiceList;
public Chooser(Collection<T> choices) { choiceList = new ArrayList<>(choices); }  // slightly longer/slower, never CCE
```
**Pitfalls:** `Collection.toArray()` without args returns `Object[]` (casting to `String[]` throws): use `toArray(String[]::new)`. Never expose `T[]` from generic code (`return List<T>`, or take an `IntFunction<T[]>`).
**Java 10-21:** `Collection.toArray(IntFunction<T[]>)` (11). No official change to erasure rules through Java 25 (Valhalla pending).

## Item 29: Favor generic types
**Rule:** New classes should be generic. Generify old classes that force clients to cast, without breaking them.

**Steps:** add type parameter `E`, replace `Object` with `E`, compile; `new E[n]` fails. Two fixes:
```java
// Option 1 (book's preference): E[] field, one cast; heap pollution but harmless while array never escapes
@SuppressWarnings("unchecked") public Stack() { elements = (E[]) new Object[16]; }
// Option 2: Object[] field, cast on every read, no heap pollution
@SuppressWarnings("unchecked") E result = (E) elements[--size];
```
- Consistent with Item 28: `ArrayList`, `HashMap` must be built on arrays. No primitives (`Stack<int>`). Bounded parameters (`DelayQueue<E extends Delayed>`) allow calling bound methods without casts.
- Internals: `E` erases to `Object` (or the first bound), so `(E[]) new Object[16]` is a no-op cast at runtime; if a public method returned `E[]` and a client assigned `String[]`, `checkcast [Ljava/lang/String;` fails. Generifying keeps erasure signatures, so raw clients still compile (migration compatibility); keep class name and erased signatures; renaming or changing erasure is breaking.
```java
public class ApiResponse<T> { private final T data; public T getData() { return data; } }   // no cast at callers
public sealed interface Result<T> {
    record Ok<T>(T value) implements Result<T> {}
    record Err<T>(String code, String message) implements Result<T> {}
}
String render(Result<UserDto> r) {
    return switch (r) {
        case Result.Ok<UserDto>(var user) -> user.name();
        case Result.Err<UserDto>(var code, var m) -> code + ": " + m;
    };
}
```
**Java 10-21:** avoid boxing with specialized types (`IntStream`, `IntFunction`); generics over primitives is Valhalla, not released as of Java 25.

## Item 30: Favor generic methods
**Rule:** Make type-manipulating methods generic. Declare the type parameter list between modifiers and return type.
```java
public static <E> Set<E> union(Set<E> s1, Set<E> s2) { Set<E> result = new HashSet<>(s1); result.addAll(s2); return result; }
// Item 31 relaxes this with wildcards: union(Set<? extends E> s1, Set<? extends E> s2)
```
- **Generic singleton factory:** because of erasure, one stateless immutable object can serve all types:
```java
private static final UnaryOperator<Object> IDENTITY_FN = t -> t;
@SuppressWarnings("unchecked") public static <T> UnaryOperator<T> identityFunction() { return (UnaryOperator<T>) IDENTITY_FN; }
```
(in practice `Function.identity()`; JDK: `Collections.reverseOrder()`, `Collections.emptySet()`).
- **Recursive type bound:** `public static <E extends Comparable<E>> E max(Collection<E> c)` ("E comparable to itself"); the book's `max` throws `IllegalArgumentException` on empty: better return `Optional<E>` (Item 55).
- **Internals:** type inference from arguments (and target typing since Java 8: `Set<String> s = Collections.emptySet();`); erasure turns a bounded parameter into its first bound (`<E extends Comparable<E>> E max(...)` -> `Comparable max(Collection)`); `Collections.max` uses `<T extends Object & Comparable<? super T>>` to keep the pre-Java-5 erasure; `javac` generates synthetic bridge methods (`compareTo(Object)` with `checkcast`) for generic interface implementations; `((Comparable) money).compareTo("abc")` fails inside the bridge.
```java
// Best: PECS on source and function, immutable result
public static <S, T> List<T> mapAll(Collection<? extends S> source, Function<? super S, ? extends T> fn) {
    return source.stream().<T>map(fn).toList();   // Stream.toList() since 16
}
```
**Pitfalls:** `process(List<String>)` and `process(List<Integer>)` clash after erasure ("same erasure").

## Item 31: Use bounded wildcards to increase API flexibility
**Rule:** PECS: Producer-Extends, Consumer-Super. A parameter you read `T` from is `? extends T`; one you write `T` into is `? super T`.

```java
public void pushAll(Iterable<? extends E> src) { for (E e : src) push(e); }        // producer
public void popAll(Collection<? super E> dst) { while (!isEmpty()) dst.add(pop()); } // consumer
public static <T extends Comparable<? super T>> T max(List<? extends T> list)
```
- A parameter that both produces and consumes needs the exact type (no wildcard).
- No wildcards in return types (forces clients to use them): if users must think about wildcards, the API is probably wrong.
- `Comparable` and `Comparator` are always consumers: `Comparable<? super T>`.
- Type parameter vs wildcard: if the type parameter appears once in the signature, use a wildcard. To write into `List<?>` use a private capture helper:
```java
public static void swap(List<?> list, int i, int j) { swapHelper(list, i, j); }
private static <E> void swapHelper(List<E> list, int i, int j) { list.set(i, list.set(j, list.get(i))); }
```
- Before Java 8 explicit type args were sometimes needed (`Union.<Number>union(integers, doubles)`).
**Internals:** wildcards exist only at compile time (erased); capture conversion creates `CAP#1`, which is why you cannot write an `Object` into `List<?>`.
```java
public interface EventPublisher {
    void publishAll(Collection<? extends DomainEvent> events);   // producer
    void drainTo(Collection<? super DomainEvent> sink);          // consumer
    List<DomainEvent> pending();                                 // no wildcard in return
}
```
**Pitfalls:** `List<? extends Number>` is not read-only (`remove`, `clear`, `add(null)` work): use `List.copyOf`/`unmodifiableList`. Library benchmark: `Stream.flatMap(Function<? super T, ? extends Stream<? extends R>>)`.

## Item 32: Combine generics and varargs judiciously
**Rule:** For generic varargs methods, ensure type safety, then add `@SafeVarargs`; or take a `List` instead.

**Why:** varargs creates an array; with generic element types it is non-reifiable, risking heap pollution and a hidden `ClassCastException`. Generic varargs only warns (not errors) because they are useful: `Arrays.asList`, `Collections.addAll`, `EnumSet.of`. A generic varargs method is safe if it (1) stores nothing into the array and (2) does not let the array (or a copy) escape to untrusted code.
```java
static <T> T[] toArray(T... args) { return args; }                 // leaks the array: array is really Object[]
String[] attributes = pickTwo("Good", "Fast", "Cheap");            // ClassCastException

@SafeVarargs
static <T> List<T> flatten(List<? extends T>... lists) {           // only reads the array
    List<T> result = new ArrayList<>();
    for (List<? extends T> list : lists) result.addAll(list);
    return result;
}
static <T> List<T> flatten(List<List<? extends T>> lists) { ... } // alternative: take a List
```
`@SafeVarargs` is allowed only on methods that cannot be overridden: `static`, `final`, and (Java 9) `private`. Passing the varargs array to another `@SafeVarargs` method, or to a non-varargs method that only computes over the contents, is safe.
**Internals:** inside generic `pickTwo`, `T` erased to `Object`, so the array is `anewarray Object`; the `checkcast [Ljava/lang/String;` in the caller fails. `@SafeVarargs` is the author's promise; it suppresses warnings on both sides and adds no runtime check.
**Pitfalls:** a wrongly applied `@SafeVarargs` returning `T[]` (`Tags.of`) breaks callers; instead return `List.of(tags)` (copy). A unit test that calls with `String` directly hides it. Review every `@SafeVarargs`.
**Java 10-21:** `List.of`, `Set.of`, `Map.of` use `@SafeVarargs` correctly and return immutable collections: usually the best replacement for hand-written varargs helpers. Or take `List<String> tags` and `List.copyOf` it.

## Item 33: Consider typesafe heterogeneous containers
**Rule:** To hold many types in one container, parameterize the key rather than the container; use `Class<T>` as a type token.
```java
public class Favorites {
    private final Map<Class<?>, Object> favorites = new HashMap<>();
    public <T> void putFavorite(Class<T> type, T instance) { favorites.put(Objects.requireNonNull(type), type.cast(instance)); } // dynamic cast guards raw Class
    public <T> T getFavorite(Class<T> type) { return type.cast(favorites.get(type)); }
}
f.putFavorite(String.class, "Java");  String s = f.getFavorite(String.class);
```
- Wildcard is on the key (`Class<?>`), each key carries its own value type; `Class.cast` restores it with no unchecked warning.
- Limits: non-reifiable keys are illegal (`List<String>.class` is a syntax error; `List<String>` and `List<Integer>` share `List.class`).
- Bounded type tokens: `<T extends Annotation> T getAnnotation(Class<T>)`. Use `asSubclass` to narrow `Class<?>` to `Class<? extends Annotation>` with a runtime check and no warning. The same dynamic cast trick underlies `Collections.checkedSet/List/Map`.
**Internals:** `Class` is reified, so it works as a type token; `Class.cast` is `isInstance` check + `(T) obj`. Super type tokens (Jackson `TypeReference`, Spring `ParameterizedTypeReference`, Guava `TypeToken`): an anonymous subclass `new TypeReference<List<UserDto>>() {}` stores the parameterized superclass in the `Signature` attribute, read via `getGenericSuperclass()`.
```java
public record Key<T>(String name, Class<T> type) {}   // distinct keys for same-typed values, named for debugging
public final class RequestContext {
    public static final Key<TenantId> TENANT = new Key<>("tenant", TenantId.class);
    private final Map<Key<?>, Object> attrs = new ConcurrentHashMap<>();
    public <T> void set(Key<T> k, T v) { attrs.put(k, k.type().cast(v)); }
    public <T> Optional<T> get(Key<T> k) { return Optional.ofNullable(k.type().cast(attrs.get(k))); }
}
```
**Pitfalls:** `objectMapper.readValue(json, List.class)` gives `LinkedHashMap` elements (erasure) and later `ClassCastException: LinkedHashMap cannot be cast to OrderDto`: use `new TypeReference<List<OrderDto>>() {}` or a wrapping record `OrderPage(List<OrderDto> items)`.
**Java 10-21:** `ScopedValue` (final in Java 25) is the standard form for per-request context, replacing `ThreadLocal` and hand-written context maps.

## Solution Architect takeaways: Chapter 5
- **Conventions:** build with `-Xlint:all -Werror` (at least `rawtypes,unchecked,varargs`); no raw types in new code; `@SuppressWarnings("unchecked")` only on local variables or short methods with a safety comment, never on classes; public APIs use PECS and no wildcard returns; never return `T[]` from generic code; `@SafeVarargs` only when the array is neither written nor escaping (reviewer checks both); deserialize generics only via super type tokens or wrapper records; domain results are `sealed interface` + generic records with exhaustive `switch`.
- **Trade-offs:** `List<T>` (default, type-safe) vs `T[]` (only inside high-performance internal structures or primitive arrays); wildcard (type appears once; flexible, zero runtime cost) vs type parameter (link two parameters or parameter and result); `Class<T>` token (reifiable types) vs super type token (`List<Dto>`; or a wrapper record); generic varargs + `@SafeVarargs` vs `List` (no promise needed, harder to misuse); heterogeneous container (context, plugin registry, per-type config) vs plain `Map<K,V>` (simpler when all values share a type).
- **ADR candidates:** enable `-Xlint:all` everywhere; new modules `-Werror` immediately; old modules baseline warning count and fail CI if it grows; ban class-level `@SuppressWarnings` by static analysis. All payloads get record DTOs; generic types deserialized only via `TypeReference`/`ParameterizedTypeReference` inside a shared client wrapper.
- **Review checklist:** no raw types (locals and returns included); no `new ArrayList()` without diamond; each unchecked suppression minimal and commented; no `T[]` return or exposed internal arrays; PECS for collection/function params; no wildcard returns; `Comparator`/`Comparable` as `? super T`; `@SafeVarargs` only on static/final/private and neither writes nor returns the array; no `readValue(..., List.class)` for structured data; heterogeneous containers use `Class.cast` on write; no overloads differing only in type parameters; no unnecessary bounds.
- **Detection:** `javac -Xlint:rawtypes`/`unchecked`/`varargs` with `-Werror`; Sonar `java:S3740` (raw types), `java:S1452` (wildcard return); Checkstyle/ArchUnit to restrict `SuppressWarnings` placement; review every `@SafeVarargs`; ArchUnit/CI grep for `readValue(json, List.class)`.
