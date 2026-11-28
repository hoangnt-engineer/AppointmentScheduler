# Why JPA/Hibernate, Connection Handling and Monitoring (Part II, ch. 7–8)

# Why JPA and Hibernate (ch. 7)

**Principle:** ORM doesn't hide the database; it changes thinking from "write SQL" to "transition entity state". You must still know which SQL is generated.

## What JDBC lacks (what ORM adds)
Verbose API; non-transparent batching; no built-in explicit/optimistic locking; data access coupled to transaction management; flat join results need manual object-graph rebuilding. Impedance mismatch: relational (tables, unidirectional FK) vs object (state, behavior, inheritance, bidirectional associations).

## Hibernate-only features relevant to performance
| Feature | Use | See |
|---|---|---|
| `hi/lo`, `pooled`, `pooled-lo` generators | fewer sequence calls | `identifiers-and-types.md` |
| transparent PreparedStatement batching | fewer round trips without code change | `hibernate-batching.md` |
| `@SQLInsert`, `@SQLUpdate`, `@SQLDelete` | custom CRUD SQL | – |
| `@Filter`, `@Where`, `@Formula`, `@Immutable` | filters, computed columns, read-only entities | – |
| `FlushMode` `MANUAL`, `ALWAYS` | control flush timing | `flushing.md` |
| natural id cache, 2LC strategies | caching | `caching.md` |
| `OptimisticLockType.DIRTY/ALL`, `@OptimisticLock(excluded=true)` | optimistic locking without version column | `concurrency-control.md` |
| lock timeout, skip locked | flexible pessimistic locking | `concurrency-control.md` |

Abstraction leaks: `FlushModeType.AUTO` flushes before JPQL but (native Hibernate API) not before native SQL; `FetchType.EAGER` uses JOIN on `find()` but a secondary SELECT for JPQL. Portability is valuable but performance problems occur more often than DB switches; staying within SQL-92 means giving up CTE, window functions, `MERGE`/UPSERT.

**Schema ownership:** the DB owns the schema (web app, email service, search engine, batch loader share it). Keep domain model and schema in sync with versioned migrations (Flyway) in version control — do not rely on ORM-generated schema.

## Entity lifecycle
`New` (transient) → `persist()` → `Managed` → `remove()` → `Removed` (→ `persist()` back to Managed); `Managed` → `close()/clear()/detach()` → `Detached` → `merge()` → `Managed`.
| State | Meaning | On flush |
|---|---|---|
| New | plain Java object | – |
| Managed | bound to a row and a Persistence Context, changes tracked | INSERT (new) or UPDATE (dirty) |
| Detached | context closed, no tracking | nothing |
| Removed | scheduled for deletion | DELETE |
`EntityManager` (JPA) / `Session` (Hibernate, more methods) is the gateway to the Persistence Context.

## Write-side optimizations
- Only `PreparedStatement` → SQL-injection safe and statement-cache friendly (concatenated JPQL is still injectable).
- Generated DML: changing a column type = change the field type (native queries need manual edits).
- **Write-behind:** flush as late as possible. Each DML takes row locks, so delaying DML shortens lock time. Hibernate flushes before queries to keep read-your-writes.
- Transparent batching: all changes flush together, so a single config property enables batching for existing code.
- App-level concurrency control needs an old snapshot across requests: extended Persistence Context (spans requests, can bloat) or detached entity + `merge()` (better control).

## Read-side optimizations
- ResultSet is flat, entities are graphs: to-one join = one pair per row; to-many join repeats the parent per child (needs dedup).
- **Don't fix fetch strategy in the mapping** (can't override per use case); fetching several collections causes a Cartesian product. Set fetch strategy per query.
- Fetch entities when the transaction will modify them (even in a later request). Read-only screens use projections.
- L1 cache = Persistence Context (one logical transaction); L2 cache = `EntityManagerFactory`-scoped, shared, **off by default** in Hibernate. L2 is a second source of truth: consistent only if all writes go through the same factory or distributed cache is synchronized.

## JPA vs jOOQ vs JDBC (addendum)
| Criterion | JPA/Hibernate | jOOQ | JDBC/JdbcTemplate |
|---|---|---|---|
| read-write aggregate flows, forms | excellent (dirty checking, cascade, optimistic locking) | ok, manage state yourself | all manual |
| reports, window functions, CTE, upsert | static native query, inflexible | excellent, type-safe | ok, string building error-prone |
| bulk writes | ok with SEQUENCE + batch | good, even with IDENTITY | good |
| learning curve | high (flush, fetch, proxy) | medium (know SQL) | low |
| hidden perf risk | high (N+1, EAGER, OSIV) | low | low |
Recommended: use both — Hibernate for writes and business flows, jOOQ/native SQL for complex reads and reports, same DataSource and Spring transaction. Separate the write path (entities) from the read path (DTOs) = light CQRS without two databases.

# Connection handling and monitoring (ch. 8)

## Connection in JPA / Hibernate
- persistence.xml: `transaction-type="JTA"` ↔ `<jta-data-source>`; `RESOURCE_LOCAL` ↔ `<non-jta-data-source>`. JPA 2.0 standard `javax.persistence.jdbc.driver/url/user/password` is not enough for pool config or monitoring.
| Provider | Chosen when | Note |
|---|---|---|
| `DriverManagerConnectionProvider` | standard JPA props or `hibernate.connection.url` | minimal built-in pool; Hibernate docs advise against production |
| `C3P0ConnectionProvider` | any `hibernate.c3p0.*` property | c3p0 (2001), DBCP (2002) are the oldest pools |
| `HikariCPConnectionProvider` | add `hibernate-hikaricp`, set `hibernate.connection.provider_class` | config via `hibernate.hikari.*` (e.g. `hibernate.hikari.maximumPoolSize`) |
| `DatasourceConnectionProvider` | `jta-data-source`, `non-jta-data-source` or `hibernate.connection.datasource` | only JTA-compatible one; author prefers it even with HikariCP, since an external DataSource can be wrapped with logging/metrics proxies |

## Release mode
Hibernate acquires the connection at the **first SQL statement**, not at transaction start (shorter physical transaction). `hibernate.connection.release_mode`:
| Value | Behavior |
|---|---|
| `after_transaction` | release at commit/rollback |
| `after_statement` | release after each statement and re-acquire (exists only so app servers don't report false connection leaks between EJB calls) |
| `auto` (default) | `after_transaction` for RESOURCE_LOCAL, `after_statement` for JTA |
**Pitfall:** `after_statement` costs a pool acquire/release per statement. For Spring apps without EJB, `after_transaction` is usually safe, even with a standalone JTA manager like Bitronix.

## Monitoring
```properties
hibernate.generate_statistics=true
# log at end of each Session:
# logger org.hibernate.engine.internal.StatisticalLoggingSessionEventListener = info
```
Logs nanoseconds for connection acquire/release, statement prepare/execute (book example: 10,000 statements ≈ 0.92 s execution, ≈ 37 ms connection acquisition). Deeper: extend `ConcurrentStatisticsImpl` (override `connect()`, `endTransaction()`), use `ThreadLocal` to time the physical transaction and connections per transaction, push to Dropwizard Metrics (reservoir sampling), register with `hibernate.stats.factory`. FlexyPool wraps the DataSource to measure the pool. Author: metrics are mandatory for a high-performance data access layer.

## SQL logging
| Setting | Advice |
|---|---|
| `hibernate.show_sql` | don't use (stdout, bypasses logging framework) |
| logger `org.hibernate.SQL` at debug | the right way to log SQL |
| `hibernate.format_sql` | dev only (multi-line hurts log parsing) |
| `hibernate.use_sql_comments` | dev only (`/* insert Post */`; comment is sent to DB, costs network) |

Hibernate logs only `?`. To see bind values use a Driver/DataSource proxy:
- **datasource-proxy:** code config (`ProxyDataSourceBuilder`), shows batches with batch size and params; custom listeners (e.g. count statements to detect N+1 in tests).
- **P6Spy:** `spy.properties`, can proxy the Driver (Java EE friendly); logs execution time, connection id, raw and filled statements.
```text
Name:DATA_SOURCE_PROXY, Time:1, Success:True, Type:Prepared, Batch:True,
QuerySize:1, BatchSize:3,
Query:["insert into post (title, id) values (?, ?)"],
Params:[(Post no. 0, 0),(Post no. 1, 1),(Post no. 2, 2)]
```
**Author's recommendation:** put review of ORM-generated SQL in the team's Definition of Done.

## Observability by environment (addendum)
| Env | Enable | Purpose |
|---|---|---|
| Dev | datasource-proxy with params, `format_sql` | see real SQL, spot N+1 |
| CI / integration tests | datasource-proxy + `SQLStatementCountValidator`, Hypersistence Optimizer | block N+1 and bad mappings before merge |
| Staging | `generate_statistics`, leak detection, slow query log | measure under realistic load |
| Production | Micrometer Hikari + Hibernate metrics, DB slow query log, tracing (OpenTelemetry JDBC) | alerts, trace slow request → SQL |

```java
@Bean
public DataSource dataSource(DataSourceProperties props) {
    HikariDataSource hikari = props.initializeDataSourceBuilder()
        .type(HikariDataSource.class).build();
    return ProxyDataSourceBuilder.create(hikari)
        .name("DS-Proxy")
        .logQueryBySlf4j(SLF4JLogLevel.INFO)
        .logSlowQueryBySlf4j(500, TimeUnit.MILLISECONDS)
        .countQuery() // for SQLStatementCountValidator
        .build();
}
```
Hypersistence Optimizer scans mappings/config at startup or in tests and reports EAGER, IDENTITY killing batching, unidirectional `@OneToMany`, missing `batch_size`.

Minimal data-layer dashboard: pool (active, pending, p99 acquire, max usage); Hibernate (SQL statements per request avg/p99, entities loaded per request, 2LC hit/miss); DB (top SQL by total time, lock wait, deadlock, replication lag). Alert on a sudden jump in statements per request for an endpoint: a new N+1 was just deployed.
