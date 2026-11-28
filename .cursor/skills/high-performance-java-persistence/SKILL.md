---
name: high-performance-java-persistence
description: Practical rules from Vlad Mihalcea's "High-Performance Java Persistence" covering JDBC, connection pooling (HikariCP), batching, statement caching, fetching, JPA/Hibernate entity mappings, identifiers, flushing, second-level caching, transactions, isolation levels, optimistic/pessimistic locking, and jOOQ. Use when writing or reviewing JPA, Hibernate, JDBC or Spring Data code, tuning slow queries, fixing N+1 or LazyInitializationException, configuring batch inserts, connection pools, caches, locking or isolation levels, designing entity relationships, or when the user mentions Vlad Mihalcea or High-Performance Java Persistence.
disable-model-invocation: true
---

# High-Performance Java Persistence

Distilled from an English translation of a Vietnamese summary of the book (written ~2016, Hibernate 5.2). Principles remain valid; items marked "Update" in reference files were added by the summarizer, not the book.

## How to use

- **Writing code:** read the reference file for the area you touch (table below), apply its Rule/Why/Example, and follow the checklist.
- **Reviewing / tuning:** start from the symptom table, confirm with measurements (SQL log, statement counts, p99 pool metrics), then apply the checklist. Measure before and after; don't tune by guesswork.
- Reference files use headed sections with Rule / Why / Example / Pitfalls.

## Cross-cutting principles

1. Transaction time = `t_acq + t_req + t_exec + t_res + t_idle`; every technique cuts one of these without sacrificing integrity.
2. Optimize data access first (indexes, no N+1, batching, fewer rows/columns); cache, scale up, replicas next; shard last.
3. Bigger pools are not faster (USL): keep the pool small, size it with Little's Law, confirm with p99/max, not averages.
4. Keep transactions short: no HTTP/Kafka/S3/sleep inside; never hold a transaction across user think time.
5. ORM doesn't hide the database: always look at the generated SQL and assert statement counts in integration tests.
6. Fetch exactly what the use case needs: DTO projection for read-only, entities only for data that will be modified.
7. Make every association `LAZY`; choose fetching per query.
8. Names of isolation levels differ per DB; no isolation level protects a multi-request flow: use `@Version`.
9. The DB owns the schema and integrity: constraints (NOT NULL, unique, FK, CHECK) and versioned migrations, never auto-DDL in production.
10. Use Hibernate for write/business flows and jOOQ/native SQL for complex reads, reports and bulk writes, in the same transaction.

## Symptom → fix → reference

| Symptom / need | Fix | Reference |
|---|---|---|
| Throughput drops when adding connections/threads | Smaller pool, shorter transactions, find contention | [performance-and-scalability.md](performance-and-scalability.md), [connection-pooling.md](connection-pooling.md) |
| Requests wait for a connection / pool exhausted | Little's Law sizing, `connection-timeout`, leak detection, no network calls in tx | [connection-pooling.md](connection-pooling.md) |
| Inserts/updates slow, many round trips | JDBC batching, MySQL `rewriteBatchedStatements=true`, bulk SQL | [jdbc-batching.md](jdbc-batching.md) |
| Hibernate batching not happening | `batch_size`, `order_inserts`, `order_updates`, SEQUENCE not IDENTITY | [hibernate-batching.md](hibernate-batching.md), [identifiers-and-types.md](identifiers-and-types.md) |
| Same SQL fast then slow depending on value | Bind params, skewed-data plans, `OPTION (RECOMPILE)` / force custom plan | [statement-caching-and-resultset-fetching.md](statement-caching-and-resultset-fetching.md) |
| Huge ResultSet / slow list screen | Limit in SQL, fetch size, DTO, keyset | [statement-caching-and-resultset-fetching.md](statement-caching-and-resultset-fetching.md), [jooq.md](jooq.md) |
| N+1 queries | `join fetch`, entity graph, DTO, LAZY, `assertSelectCount` | [fetching.md](fetching.md) |
| `LazyInitializationException` | Fetch in the transaction or DTO; not EAGER/OSIV | [fetching.md](fetching.md) |
| "applying in memory" pagination warning | Page ids first, then `join fetch`; or DTO | [fetching.md](fetching.md) |
| Cartesian product / `MultipleBagFetchException` | One collection per query, no EAGER collections | [fetching.md](fetching.md) |
| Extra SQL on collection add/remove | `@ManyToOne` + `@OneToMany(mappedBy)` + helpers, `Set` | [relationships.md](relationships.md) |
| Extra SELECT for `@OneToOne` | Unidirectional `@OneToOne` + `@MapsId` | [relationships.md](relationships.md) |
| Polymorphic queries slow / inheritance choice | Pick strategy by read/write/integrity trade-off | [inheritance.md](inheritance.md) |
| Slow flush, high memory, odd INSERT/DELETE order | Read-only, flush+clear, flush order rules | [flushing.md](flushing.md) |
| Unique violation after remove+persist | `flush()` after `remove()` or UPDATE instead | [flushing.md](flushing.md) |
| Choosing id strategy / ID generation slow | SEQUENCE + pooled, `allocationSize` = `INCREMENT BY` | [identifiers-and-types.md](identifiers-and-types.md) |
| Need to cache entities/queries | 2LC strategies, evict after commit, Redis cache-aside | [caching.md](caching.md) |
| Lost update, write skew, deadlock | Isolation matrix, `@Version`, atomic SQL, retry | [transactions-and-isolation.md](transactions-and-isolation.md), [concurrency-control.md](concurrency-control.md) |
| Spring `@Transactional` rollback/readOnly/propagation questions | Propagation table, `rollbackFor` | [transactions-and-isolation.md](transactions-and-isolation.md) |
| Pessimistic locks, queues, aggregate versioning | `FOR UPDATE` + timeout, `SKIP LOCKED`, `FORCE_INCREMENT` | [concurrency-control.md](concurrency-control.md) |
| Can't see bind values / need metrics | datasource-proxy, P6Spy, `generate_statistics` | [orm-fundamentals-and-monitoring.md](orm-fundamentals-and-monitoring.md) |
| Upsert, window functions, CTE, keyset, bulk insert on MySQL | jOOQ | [jooq.md](jooq.md) |
| Property cheat sheet, production checklist, interview/scenario answers, Node/Prisma mapping | – | [config-and-checklists.md](config-and-checklists.md) |

## Review checklist

**Entities / mappings**
- [ ] All `@ManyToOne` / `@OneToOne` have `fetch = FetchType.LAZY`; no EAGER collections.
- [ ] No unidirectional `@OneToMany`; bidirectional ones use `mappedBy` + add/remove helpers; `Set` for `@ManyToMany`; no cascade REMOVE on `@ManyToMany`.
- [ ] `@OneToOne` uses `@MapsId` (unidirectional from the child).
- [ ] `equals/hashCode` safe across entity states (business key, or id + constant hashCode).
- [ ] `@Version` on entities edited through forms; enums `EnumType.STRING`; money as `BigDecimal`; time in UTC.
- [ ] IDs: SEQUENCE + pooled, `allocationSize` matches DB `INCREMENT BY`; IDENTITY only where batching is irrelevant.
- [ ] DB constraints present (NOT NULL, unique, FK, CHECK); indexes on queried FKs and keyset sort columns.

**Queries**
- [ ] Read-only screens use DTO projection with only needed columns.
- [ ] Every list is bounded, `ORDER BY` on a unique key; deep pages use keyset.
- [ ] No `join fetch` of several collections, none combined with `setMaxResults`.
- [ ] Bind parameters only; `IN` lists padded (`in_clause_parameter_padding=true`).
- [ ] Integration tests assert SQL statement counts; entities are never serialized to JSON.
- [ ] `spring.jpa.open-in-view=false`.

**Transactions / concurrency**
- [ ] Boundaries explicit at the service layer; `readOnly = true` for read-only services.
- [ ] No external calls inside a transaction; big jobs commit in chunks (flush + clear).
- [ ] `rollbackFor` for checked exceptions; no swallowed exceptions inside `@Transactional`.
- [ ] Known default isolation of the DB; multi-row invariants protected by constraint, row lock or Serializable + retry.
- [ ] Pessimistic locks have a timeout and consistent lock order; retry only whole, idempotent transactions.

**Config / observability**
- [ ] Pool sized from measurements; sum of all instances < DB `max_connections`.
- [ ] Batching confirmed in logs (`Batch:True, BatchSize:30`), not just configured.
- [ ] Dashboards: pool p99 acquire / max usage, SQL per request, top SQL, lock waits, replication lag.

## Key properties (all from the source)

```properties
# Hibernate batching
hibernate.jdbc.batch_size=30
hibernate.order_inserts=true
hibernate.order_updates=true
hibernate.jdbc.batch_versioned_data=true
# Connections / diagnostics
hibernate.connection.release_mode=after_transaction
hibernate.connection.provider_disables_autocommit=true   # with pool auto-commit=false (5.2.10+)
hibernate.generate_statistics=true                       # when measuring
# Queries
hibernate.jdbc.fetch_size=50                             # Oracle default is 10
hibernate.query.plan_cache_max_size=2048                 # default; size to fit all queries
hibernate.query.passDistinctThrough=false                # 5.2.2+
hibernate.query.fail_on_pagination_over_collection_fetch=true  # 5.2.13+
in_clause_parameter_padding=true                         # Hibernate 5.2.18+, pads IN lists to power of 2
# Cache
hibernate.cache.region.factory_class=<provider factory>  # required, else nothing is cached
# Lock hint: javax.persistence.lock.timeout (ms) on every pessimistic lock
```
JDBC: MySQL `rewriteBatchedStatements=true`, `cachePrepStmts=true`, `useServerPrepStmts=true`, raise `prepStmtCacheSqlLimit`; PostgreSQL `prepareThreshold=5`. Pool (HikariCP): short `connection-timeout`, `leak-detection-threshold`, `auto-commit=false`. Full table and rationale: [config-and-checklists.md](config-and-checklists.md).

## Reference files

- [performance-and-scalability.md](performance-and-scalability.md): response time vs throughput, USL, replication, sharding, multi-tenancy, capacity planning (ch. 1).
- [connection-pooling.md](connection-pooling.md): DataSource/pool, Little's Law, HikariCP/FlexyPool metrics (ch. 2).
- [jdbc-batching.md](jdbc-batching.md): PreparedStatement batching, bulk SQL, generated keys (ch. 3).
- [statement-caching-and-resultset-fetching.md](statement-caching-and-resultset-fetching.md): plan caches, skewed data, ResultSet, fetch size, limits (ch. 4–5).
- [transactions-and-isolation.md](transactions-and-isolation.md): ACID, 2PL/MVCC, seven anomalies, isolation matrix per DB, propagation, JTA (ch. 6).
- [orm-fundamentals-and-monitoring.md](orm-fundamentals-and-monitoring.md): why JPA/Hibernate, entity lifecycle, release mode, SQL logging, proxies (ch. 7–8).
- [identifiers-and-types.md](identifiers-and-types.md): column types, natural vs surrogate keys, UUID, generators, optimizers (ch. 9).
- [relationships.md](relationships.md): `@ManyToOne`, `@OneToMany`, `@OneToOne`, `@ManyToMany`, `equals/hashCode` (ch. 10).
- [inheritance.md](inheritance.md): SINGLE_TABLE, JOINED, TABLE_PER_CLASS, `@MappedSuperclass` (ch. 11).
- [flushing.md](flushing.md): flush modes, action queue order, dirty checking, bytecode enhancement (ch. 12).
- [hibernate-batching.md](hibernate-batching.md): batch INSERT/UPDATE/DELETE in Hibernate (ch. 13).
- [fetching.md](fetching.md): DTO, EAGER/LAZY, N+1, OSIV, pagination, query plan cache (ch. 14).
- [caching.md](caching.md): cache layers, sync strategies, 2LC, concurrency strategies, query cache (ch. 15).
- [concurrency-control.md](concurrency-control.md): `@Version`, lock modes, SKIP LOCKED, FORCE_INCREMENT (ch. 16).
- [jooq.md](jooq.md): jOOQ, upsert, batch, keyset pagination (ch. 17).
- [config-and-checklists.md](config-and-checklists.md): config cheat sheet, 20 rules, production checklist, scenario Q&A, non-Java mapping.
