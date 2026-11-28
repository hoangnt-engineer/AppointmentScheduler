# Statement Caching and ResultSet Fetching (Part I, ch. 4–5)

# Statement caching (ch. 4)

## Statement lifecycle
Parser (syntax/semantics) → Optimizer (cost-based execution plan: scan vs index, join type nested loop/hash/sort-merge, join order; planning time counts toward response time and has a fixed time budget, so it may not find the best plan) → Executor (storage + transaction engines). Plans can be cached; the cache is bounded, DDL invalidates plans, and a bad plan reused hurts repeatedly.

See plans: Oracle `EXPLAIN PLAN FOR ...` + `dbms_xplan.display()`; PostgreSQL `EXPLAIN [ANALYZE]`; SQL Server Management Studio / `SET SHOWPLAN_ALL ON`; MySQL `EXPLAIN` (5.6.5+: `EXPLAIN FORMAT=JSON`).

Measured gain of plan caching (queries/min, JOIN + nested EXISTS): +20.83%, +55.56%, +42.61%, and +0.18% for the DB that doesn't cache plans (very likely MySQL).

## Rule: bind parameters, never concatenated values
**Why:** DBs hash the SQL string as cache key; one different character = new plan. `WHERE id = 1` / `= 2` yields a plan per value; `?` yields one. If legacy code can't be fixed: Oracle `ALTER SESSION SET cursor_sharing=force`, SQL Server `ALTER DATABASE ... SET PARAMETERIZATION FORCED`.

## Pitfall: skewed data and cached plans
Index only helps for low selectivity (random reads are slower than sequential scans). Example `task` table, 100,000 rows: `TO_DO` 1% → index scan, `FAILED` 4% → index scan, `DONE` 95% → sequential scan. A cached "index scan" plan (built for `TO_DO`) reused for `DONE` reads 95,000 rows randomly: far slower.

| DB | Plan caching | Skew handling |
|---|---|---|
| Oracle | Shared Pool; soft parse (hit) vs hard parse (miss; avoid in high-load OLTP); SQL must be identical incl. case/whitespace | bind peeking; since 11g adaptive cursor sharing (multiple plans per selectivity range) |
| SQL Server | procedure cache for Statement and PreparedStatement; always schema-qualify (`etl.task`) | parameter sniffing; auto recompile on poor performance/stats change; skewed → `OPTION (RECOMPILE)` |
| PostgreSQL | pre-9.2 planned at prepare without bind values; 9.2+ prepare only parses, plans at execute with real values. `prepareThreshold=5`: driver creates a server-side statement only after 5 executions | after a few runs, switches to a generic plan if cost doesn't depend on bind value |
| MySQL | no plan cache; parse tree pre-optimized (5.7.4+), rest optimized per execution | unaffected by skew. Driver 5.0.5+ emulates prepared statements; real ones need `useServerPrepStmts=true` + `cachePrepStmts=true` |

## Client-side statement cache
Per connection, keyed by SQL string; avoids recreating statement objects/metadata. Only `PreparedStatement` / `CallableStatement` benefit.

| Driver | Config |
|---|---|
| Oracle | off by default. Implicit cache: `oracle.jdbc.implicitStatementCacheSize` (metadata only, set on DataSource); caches everything, so one-shot queries can evict hot ones → `setPoolable(false)`. Explicit cache: Oracle API `getStatementWithKey` (Oracle-specific) |
| SQL Server | Microsoft driver 4.2: not available; jTDS caches 500 statements per connection |
| PostgreSQL | auto-cache since driver 9.4-1202: `preparedStatementCacheQueries` default 256, `preparedStatementCacheSizeMiB` default 5; `setPoolable` no effect |
| MySQL | `cachePrepStmts` (off by default), `prepStmtCacheSize` default 25, `prepStmtCacheSqlLimit` default 256 chars — ORM SQL is often longer, so raise it |

## Troubleshooting table (summarizer addendum)
| Symptom | Cause | Fix |
|---|---|---|
| same SQL sometimes fast, sometimes very slow | plan cached for rare value | SQL Server `OPTION (RECOMPILE)`; PostgreSQL `plan_cache_mode = force_custom_plan` (12+); jOOQ inline values |
| slow after fast data growth | stale statistics | `ANALYZE` / update statistics, check auto-analyze |
| high DB CPU, many near-identical statements | values concatenated | use bind parameters; temporarily force parameterization |
| many `IN (?, ?, ...)` of varying length | each length = new SQL | Hibernate `in_clause_parameter_padding=true` (5.2.18+, pads to power of 2) |

Measure with PostgreSQL `pg_stat_statements` (order by total time), SQL Server Query Store (plan changes, force good plan), Oracle AWR (hard parses/s, top SQL). Alert when a top-10 statement doubles its avg time vs last week.

# ResultSet fetching (ch. 5)

Principle: fetch less = faster and less impact on concurrent transactions.

## ResultSet properties
| Property | Values | Note |
|---|---|---|
| Scrollability | `TYPE_FORWARD_ONLY` (default), `TYPE_SCROLL_INSENSITIVE`, `TYPE_SCROLL_SENSITIVE` | Oracle: client-side emulation (big results can fill client memory); SQL Server: all three; PostgreSQL: forward-only & insensitive; MySQL: always insensitive |
| Updatability | `CONCUR_READ_ONLY` (default), `CONCUR_UPDATABLE` | updating through cursors is a two-tier mindset; web apps read/write in different requests |
| Holdability | `CLOSE_CURSORS_AT_COMMIT`, `HOLD_CURSORS_OVER_COMMIT` | Oracle/MySQL only hold-over-commit; PostgreSQL closes at commit |

**Rule:** keep forward-only + read-only (faster on all DBs); always close `ResultSet` and `Statement` yourself (connections are reused, open cursors hold resources).

## Fetch size
`statement.setFetchSize(n)` is a driver hint (rows per round trip); 0 = driver decides.
| DB | Default / detail |
|---|---|
| Oracle | 10. 10g/11g drivers pre-allocate buffers = fetch size × max column size (a `VARCHAR2(4000)` holding 5 chars still costs 4000 bytes/row); 12c allocates lazily. Oracle docs: not above 100 |
| SQL Server | adaptive buffering (forward-only, read-only) |
| PostgreSQL | fetches everything. To stream: forward-only, positive fetch size, **autocommit off** (inside transaction) |
| MySQL | fetches everything (most efficient by protocol). Stream with `Integer.MIN_VALUE` (row by row; connection locked until stream closes) or `useCursorFetch=true` + positive fetch size |

Benchmark 10,000 rows: fetch size 1 = 10,000 round trips; strong improvement until ~100, diminishing after.

## Too many rows
Unbounded queries only get slow in production as tables grow. Limit rows for predictable response time and earlier lock release; batch jobs should process in chunks (avoid long transactions pressuring undo/redo logs; enables parallelism).

**Best: limit in SQL** (optimizer can pick an index scan instead of full scan + sort):
```sql
-- SQL:2008 (Oracle 12c, SQL Server 2012, PostgreSQL 8.4+)
SELECT ... ORDER BY id OFFSET ? ROWS FETCH FIRST (?) ROWS ONLY
-- older Oracle:   SELECT * FROM (SELECT ... ORDER BY id) WHERE ROWNUM <= ?
-- older SQL Server: SELECT TOP (?) ... ORDER BY id
-- PostgreSQL, MySQL: SELECT ... ORDER BY id LIMIT ?
```
**`setMaxRows(n)`** is portable but the spec only requires discarding extra rows: Oracle stops streaming but optimizer unaware (may skip index); SQL Server sends `SET ROWCOUNT N` (execution only, no plan effect; Microsoft recommends `TOP`/`FETCH`); PostgreSQL sends maxRows with the query and the optimizer uses it (best); MySQL doesn't send it to the server (saves a little network).
Experiment (100,000 post, 1,000,000 comment): fetch-all time grows with size; SQL limit of 100 was fastest.

## Too many columns
`SELECT *` over a 3-table join is clearly slower than one column. ORMs fetch all columns to build entities; unnoticeable for small results, expensive for large. Fetch only columns the use case needs.

## Reading large data (addendum)
| Need | Approach |
|---|---|
| list screen | paginate in SQL, DTO with only needed columns; deep pages → keyset |
| process whole table | keyset by id, each chunk one short transaction |
| export millions of rows | stream via cursor (PostgreSQL positive fetch size in a transaction; MySQL `Integer.MIN_VALUE`), write straight to file, read-only transaction |
| aggregate reports | let DB compute (`GROUP BY`, window functions) |

```java
@Transactional(readOnly = true)
public void exportPosts(Writer out) {
    try (Stream<PostDto> s = em.createQuery(
            "select new PostDto(p.id, p.title) from Post p", PostDto.class)
            .setHint("org.hibernate.fetchSize", 500) // PostgreSQL: uses cursor
            .getResultStream()) {
        s.forEach(dto -> write(out, dto));
    }
}
```
Checklist: every list query has an upper bound; no `findAll()` on growing tables; no big LOB/JSON columns in list queries.
