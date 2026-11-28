# Config Cheat Sheet, Senior Rules, Production Checklist, Scenario Q&A, Non-Java Mapping

## Configuration cheat sheet
| Property | Suggested | Why | Detail file |
|---|---|---|---|
| `hibernate.jdbc.batch_size` | 10–30 | enable batching | `hibernate-batching.md` |
| `hibernate.order_inserts`, `hibernate.order_updates` | `true` | don't cut batches on interleaved entity types | `hibernate-batching.md` |
| `hibernate.jdbc.batch_versioned_data` | `true` | batching for `@Version` entities | `hibernate-batching.md` |
| `@GeneratedValue(SEQUENCE)` + `allocationSize` | ≈ rows inserted per transaction | pooled optimizer, keeps batching | `identifiers-and-types.md` |
| every association | `FetchType.LAZY` | choose fetch per query | `fetching.md` |
| `hibernate.jdbc.fetch_size` | Oracle 50–100 | Oracle default is 10 | `statement-caching-and-resultset-fetching.md`, `fetching.md` |
| `hibernate.query.plan_cache_max_size` | ≥ number of distinct queries | avoid recompilation | `fetching.md` |
| `hibernate.query.passDistinctThrough` | `false` (5.2.2+) | drop useless SQL `DISTINCT` | `fetching.md` |
| `hibernate.connection.release_mode` | `after_transaction` | don't acquire/release per statement | `orm-fundamentals-and-monitoring.md` |
| `hibernate.generate_statistics` | `true` when measuring | track connections, statements, cache | `orm-fundamentals-and-monitoring.md`, `caching.md` |
| logger `org.hibernate.SQL` | debug (dev) | instead of `show_sql` | `orm-fundamentals-and-monitoring.md` |
| `hibernate.cache.region.factory_class` | specific provider | without it 2LC does nothing | `caching.md` |
| hint `javax.persistence.lock.timeout` | always set | never wait for a lock forever | `concurrency-control.md` |
| MySQL `rewriteBatchedStatements` | `true` | real batching | `jdbc-batching.md` |
| MySQL `cachePrepStmts`, `useServerPrepStmts`, `prepStmtCacheSqlLimit` | `true`, `true`, raise | statement cache | `statement-caching-and-resultset-fetching.md` |
| PostgreSQL `prepareThreshold` | 5 (default) | executions before server-side prepare | `statement-caching-and-resultset-fetching.md` |
| Spring `@Transactional(readOnly = true)` | read-only services | skip dirty checking, replica routing | `transactions-and-isolation.md`, `flushing.md` |
| `spring.jpa.open-in-view`, `enable_lazy_load_no_trans` | `false` | anti-patterns | `fetching.md` |

## 20 rules a senior must know
1. Small pool, measure p99; beyond `N_max = √((1−α)/β)` throughput drops.
2. Short transactions: acquire late, release early, never hold across user think time or HTTP calls.
3. SEQUENCE + pooled optimizer + `batch_size` + `order_inserts`; IDENTITY silently disables insert batching.
4. Bulk SQL ~10x faster than batching; batching still needed for per-row optimistic locking.
5. Always bind parameters; know how your DB handles plans with skewed data.
6. Limit rows in SQL (`LIMIT`, `FETCH`), fetch only needed columns.
7. Don't trust isolation level names; read the per-DB matrix. Read Committed allows lost update.
8. No isolation level protects a multi-request flow: use `@Version`.
9. Checked exceptions don't roll back in Spring unless `rollbackFor`.
10. All associations LAZY; fetch per query; DTO for read-only screens.
11. EAGER + JPQL still gives N+1; only `join fetch` gives one statement.
12. Integration tests must assert SQL statement counts.
13. Don't join fetch several collections; don't join fetch a collection with pagination.
14. `@ManyToOne` + `@OneToMany(mappedBy)` with helpers; `Set` for collections; `@OneToOne` with `@MapsId`.
15. Entity `equals/hashCode`: business key, or id + constant hashCode.
16. Flush: INSERT runs before DELETE; Hibernate native API doesn't flush before native SQL.
17. Smallest possible Persistence Context: read-only, flush + clear per chunk.
18. 2LC: READ_ONLY for immutable data, READ_WRITE for most; query cache only for rarely changed data.
19. Locks: always a timeout; SKIP LOCKED for queues; FORCE_INCREMENT for aggregate roots.
20. Big tables, deep pages: keyset instead of offset.

## Production checklist for the data layer
- **Connections/transactions:** pool sized from measurements, sum over all instances < DB limit; short connection timeout for web, leak detection in staging; no outbound network calls in a transaction; `readOnly = true` for read-only services, replica routing if any; retry for serialization failure, deadlock, optimistic lock.
- **Mapping:** SEQUENCE + pooled, `allocationSize` matches migration; all associations LAZY, no unidirectional `@OneToMany`; `Set` for `@ManyToMany`, no cascade REMOVE; safe `equals/hashCode`, enums as STRING; `@Version` on form-edited entities.
- **Queries:** DTO for reads; every list limited with a unique `ORDER BY`; no join fetch of collection + pagination or of multiple collections; SQL-count tests for key endpoints; OSIV off, never return entities as JSON; plan cache large enough, `in_clause_parameter_padding` on.
- **Writes/cache:** `batch_size`, `order_inserts`, `order_updates` on and batches seen in log; big jobs commit per chunk with flush + clear; explicit cache strategy per data type, evict after commit; pessimistic locks with timeout and consistent lock order.
- **Observability:** pool dashboard (p99 acquire, max usage), SQL per request, top SQL; DB slow query log, tracing down to SQL; alerts on long transactions, deadlocks, replication lag.
- **Schema:** versioned migrations (Flyway/Liquibase), no auto-DDL in production; DB constraints (NOT NULL, unique, FK, CHECK); indexes for every queried FK and keyset sort columns.

## Scenario Q&A (reasoning, condensed)
**Size a pool / why bigger isn't faster?** Little's Law (`L=λ·W`, 50 req/s × 0.1 s = 5), burst check with `μ = size / lease time`, confirm with p99 of concurrent connections, acquire time, lease time. USL: peak at `N_max`, beyond it contention (α) and coherency (β) reduce throughput.

**MySQL batch insert not faster?** Connector/J needs `rewriteBatchedStatements=true`; IDENTITY entities make Hibernate disable insert batching. Use jOOQ for bulk insert.

**hi/lo vs pooled vs pooled-lo?** hi/lo stores the group number (external clients collide unless they know the algorithm); pooled stores range upper bound; pooled-lo the lower bound; both match real ids so external clients just call `nextval`.

**Skewed data plans?** Oracle bind peeking + adaptive cursor sharing (11g); SQL Server parameter sniffing + `OPTION (RECOMPILE)`; PostgreSQL 9.2+ plans at execute, generic plan after a few runs; MySQL no plan cache; jOOQ can inline values.

**Write skew by DB?** Oracle: even "Serializable" (really snapshot isolation). PostgreSQL: Repeatable Read (Serializable/SSI prevents). MySQL: Repeatable Read (Serializable adds read locks and prevents).

**MySQL Repeatable Read and lost update?** Not prevented: snapshot stops non-repeatable read but UPDATE reads latest data and overwrites. PostgreSQL RR aborts the second tx; SQL Server RR holds read locks.

**Serializable doesn't stop form-based lost update?** Read and write are different DB transactions; use `UPDATE ... WHERE id=? AND version=?`.

**Spring `@Transactional` default exceptions?** Rollback on `RuntimeException` and `Error`, commit on checked (use `rollbackFor`); `readOnly=true` goes to Hibernate and JDBC; per-transaction isolation only with `JpaTransactionManager`.

**Remove first element of unidirectional List `@OneToMany`?** Deletes all join rows of the parent, re-inserts the rest, then deletes the child (if orphanRemoval). Fix: `@OneToMany(mappedBy)` + `@ManyToOne`, or `Set`.

**READ_WRITE vs rollback:** Lock stuck until timeout (Ehcache 120 s); with many writes and rollbacks choose TRANSACTIONAL.

**Why is query cache disappointing?** Stores only ids (entities must be cached too); invalidated per table on any change; native UPDATE clears all unless `addSynchronizedEntityClass`.

**Two users edit different columns of the same `@Version` entity:** second gets `OptimisticLockException`. Split entity by write responsibility, or `OptimisticLockType.DIRTY` + `@DynamicUpdate` (not for detached).

**Workers pulling PENDING rows from a table:** `SELECT ... FOR UPDATE SKIP LOCKED` with a wide enough limit + lock timeout; on Oracle avoid DISTINCT/GROUP BY/offset in locking queries (follow-on locking → spurious `OptimisticLockException`).

**OPTIMISTIC vs *_FORCE_INCREMENT:** OPTIMISTIC = SELECT version before commit (race window); OPTIMISTIC_FORCE_INCREMENT = UPDATE bumping version (safe, detects at commit); PESSIMISTIC_FORCE_INCREMENT = `FOR UPDATE` + immediate bump (waiters queue, early detection).

**Offset slow on deep pages?** DB reads and discards all rows before offset; keyset `WHERE (created_on, id) < (?, ?) LIMIT n` on composite index; no jump-to-page-N.

**Investigate p99 80 ms → 2 s after deploy with normal DB CPU:** time isn't in SQL execution. Check pool wait (`hikaricp_connections_pending`, acquire p99), SQL statements per request (new N+1), max lease time (network call inside tx), DB lock waits; compare before/after and diff repository/service code.

**30 pods × pool 20, PostgreSQL `max_connections=300`:** up to 600 > limit → "too many clients" on scale/rolling deploy. Reduce pool per pod from measurements, add PgBouncer (transaction mode), or fewer instances; raising `max_connections` is poor (process per connection).

**Replica vs cache:** replica for varied queries (filters, reports) tolerating ms–seconds lag, full SQL; cache for repeated key-based reads needing lowest latency with a clear invalidation path. Often both.

**Prevent double room booking:** strongest = DB constraint (PostgreSQL exclusion constraint on `(room_id, date range)`, or room-date table with unique `(room_id, date)`), app catches violation → 409. Alternatives: `SELECT ... FOR UPDATE` on room row then check overlap, or Serializable with retry. App-only check isn't enough (write skew).

**IDENTITY → SEQUENCE on a live table:** create sequence starting at `max(id)` + safe margin with `INCREMENT BY` = `allocationSize`; switch mapping to SEQUENCE + pooled; keep column `DEFAULT nextval` so other clients still insert (pooled is compatible); deploy and verify batches in log; no data change needed.

**DB write + Kafka event without 2PC:** transactional outbox (order row + outbox row in same tx; poller/CDC such as Debezium publishes and marks sent); idempotent consumers.

**When to bypass Hibernate:** needs DB features JPQL lacks (window functions, recursive CTE, upsert, lateral join), max-speed bulk writes, reports returning aggregates; same transaction and DataSource.

**Multi-tenant SaaS (2000 small + few large):** hybrid: shared tables with `tenant_id` (RLS or `@Filter`, indexes starting with `tenant_id`) for most; big/legal tenants in their own DB; route DataSource by tenant; watch total pool count.

**Team proposes Serializable globally:** logically safer but costs: PostgreSQL aborts (retry everywhere), SQL Server 2PL locks more/deadlocks, Oracle "Serializable" still has write skew. Prefer Read Committed + `@Version`, protect specific multi-row rules with constraints, row locks, or local Serializable with retry.

**Order list slows over time:** unbounded query? large OFFSET? `ORDER BY` on indexed column? heavy columns? N+1 for customer? Fix: DTO projection, index `(status, created_on)`, keyset, default date-range filter.

**Don't return JPA entities from REST:** Jackson triggers lazy loads (N+1/`LazyInitializationException`), infinite loops on bidirectional relations, leaks internal fields, couples API to schema.

**2LC vs Redis for read-heavy Product:** 2LC if only one app writes via Hibernate and you want consistency without sync code; Redis for many reading services, full aggregates, or cache surviving restart; distributed 2LC usually lacks TRANSACTIONAL.

**Keep N+1 out of new code:** SQL-count assertions on key endpoints, Hypersistence Optimizer in tests, OSIV off, fetching in review checklist, SQL-per-request dashboard alert after deploy.

**Table-based job queue on PostgreSQL:** table `job(id, status, run_at, attempts, payload)`; worker short tx: `SELECT ... WHERE status='READY' AND run_at <= now() ORDER BY run_at LIMIT 10 FOR UPDATE SKIP LOCKED`, process, update status; index `(status, run_at)`; attempts + backoff, purge old jobs; fine for moderate volume, use a broker for huge volume/fan-out.

**20-minute batch transaction breaks:** row locks block users; PostgreSQL can't VACUUM old versions (bloat); MySQL undo grows; SQL Server log can't truncate; failure at minute 19 rolls back all; connection pinned. Use committed chunks, saved progress, keyset by id.

**UUID PK when:** ids generated at client/offline, merging many sources, multi-master. Prefer time-ordered (v7), native 16-byte type; to merely hide ids from the API keep numeric key + public UUID column.

**2PC (XA) between DB and broker?** slower (prepare round trip), broker must support XA, durable transaction manager with recovery, coordinator crash leaves resources holding locks; outbox + idempotent consumer usually equivalent with less risk.

**Is a new index used?** `EXPLAIN (ANALYZE)` with real common and rare values; `pg_stat_user_indexes.idx_scan` after deploy; check statistics fresh; drop unused indexes (they slow every write).

**Optimistic failures keep happening on one entity:** find which columns each party edits; independent columns → split entity or atomic SQL for counters; same hot value → short pessimistic lock or serialized queue.

**Replica lag 5 s at peak:** users don't see own edits, lists jump backwards (monotonic reads), reports off. Short term: post-write reads from primary, replica-sticky sessions. Long term: find the cause (big transactions, weak replica I/O, long queries on replica blocking replay), more replica resources, avoid big single writes.

**"Works locally, wrong in production":** small local data hides N+1/full scans; single user hides races (lost update, write skew); no replica hides stale reads; no load never exhausts the pool → SQL-count tests, concurrent tests, production metrics.

## Applying outside Java (Node, Prisma, other ORMs)
| Book idea | Prisma/Node equivalent |
|---|---|
| pool sizing (ch. 1–2) | `connection_limit` in URL; Little's Law and USL apply; measure pool wait |
| short transactions (ch. 6) | no HTTP/Kafka/S3 inside `$transaction`; interactive transactions hold the connection for the whole callback |
| N+1 (ch. 14) | loops calling `findUnique`, GraphQL resolvers hitting the DB per element; enable query log and assert counts in tests |
| DTO projection | use `select` instead of the whole model, esp. large JSON/text columns |
| Cartesian product | `include` of several one-to-many at once; consider separate queries |
| lost update (ch. 6, 16) | PostgreSQL Read Committed still allows it; version column `updateMany({ where: { id, version } })` and check `count === 0`, or atomic `{ increment: 1 }` |
| pessimistic lock / queue (ch. 16) | `$queryRaw` with `SELECT ... FOR UPDATE SKIP LOCKED` in a transaction with `SET LOCAL lock_timeout` |
| keyset (ch. 17) | Prisma cursor pagination (`cursor` + `take`) is keyset; `orderBy` needs a unique tie-breaker |
| upsert (ch. 17) | Prisma `upsert`, or raw `INSERT ... ON CONFLICT` for high concurrency |
| idempotency + DB constraints (ch. 6) | Kafka/SQS redelivery: a DB unique constraint is the last line of defense |
