# jOOQ (Part III, ch. 17)

jOOQ is a type-safe SQL query builder, **not an ORM**: what you write is the SQL that runs; no state management. Hibernate excels at read-write entity transactions; reports, ETL, window functions, CTEs and upserts need dynamic SQL, where JPA native queries are only static strings. Use jOOQ for: reports, upsert, bulk writes, keyset pagination.

## How it works
```java
DSLContext sql = DSL.using(connection, SQLDialect.POSTGRES);
sql.insertInto(POST).columns(POST.ID, POST.TITLE).values(1L, "jOOQ").execute();
sql.update(POST).set(POST.TITLE, "jOOQ 3").where(POST.ID.eq(1L)).execute();
Result<Record> rows = sql.select().from(POST).where(POST.ID.eq(1L)).fetch();
```
Dialect decides the generated SQL. `execute()` returns affected rows, `fetch()` returns results. Code generation reads DB metadata and generates `POST`, `POST.TITLE`: types checked at compile time, renamed columns break the build instead of runtime, IDE completion. **Author: always use the generated schema when possible.**

## Upsert: one API, four syntaxes
```java
sql.insertInto(POST_DETAILS)
   .columns(POST_DETAILS.ID, POST_DETAILS.CREATED_BY, POST_DETAILS.CREATED_ON)
   .values(id, owner, timestamp)
   .onDuplicateKeyUpdate()
   .set(POST_DETAILS.UPDATED_BY, owner)
   .set(POST_DETAILS.UPDATED_ON, timestamp)
   .execute();
```
| DB | Generated SQL |
|---|---|
| Oracle | `MERGE INTO post_details USING (SELECT 1 "one" FROM dual) ON (post_details.id = 1) WHEN MATCHED THEN UPDATE SET ... WHEN NOT MATCHED THEN INSERT ...` |
| SQL Server | `MERGE` with dummy table `(SELECT 1 [one]) AS dummy([one])` |
| PostgreSQL | `INSERT ... ON CONFLICT (id) DO UPDATE SET ...` |
| MySQL | `INSERT ... ON DUPLICATE KEY UPDATE ...` |
`MERGE` (SQL:2003) is more general than upsert (insert, update, delete, sync two tables). Book test: Alice and Bob upsert the same key concurrently; one inserts, the other updates, no errors.

## Batch, inlined parameters, complex queries
- **Batch with IDENTITY:** Hibernate can't batch inserts with IDENTITY (and MySQL basically has only IDENTITY). jOOQ manages no entities, so it can: `sql.batch(insertInto(POST, POST.TITLE).values("?"))`, call `bind(...)` in a loop, then `execute()`. On MySQL becomes one multi-`VALUES` INSERT. **Author recommends jOOQ for bulk inserts when using Hibernate on MySQL.**
- **Inline parameters:** default is `PreparedStatement` with `?`. With skewed data (see `statement-caching-and-resultset-fetching.md`) a cached plan can be wrong; the SQL string is the plan-cache key, so inlining gives each value its own plan: `new Settings().withStatementType(StatementType.STATIC_STATEMENT)`. jOOQ escapes values safely. **Never concatenate strings yourself.**
- **Complex queries:** window functions (`denseRank().over(orderBy(...))`, `sum(...).over(partitionBy(...))`), derived tables, `withRecursive(...)`; subqueries split into reusable methods.
- **Stored procedures:** code generator emits a Java class per function with typed parameter setters; author: probably the best tool for calling stored procedures.
- **Streaming:** `try (Stream<Record> s = sql.selectFrom(...).stream()) { ... }` iterates big results via cursor, but holds a transaction and cursor for long; small chunks usually fit better.

## Keyset pagination
Offset pagination works only for small results or the first pages; deeper pages make the DB read and discard more rows.
```sql
-- Offset: page 2001 reads and discards 10,000 rows
SELECT id, title, created_on FROM post
ORDER BY created_on DESC, id DESC
LIMIT 5 OFFSET 10000;

-- Keyset: start right after the last row of the previous page (PostgreSQL row-value comparison)
SELECT id, title, created_on FROM post
WHERE (created_on, id) < ('2016-10-01 12:00:00', 4567)
ORDER BY created_on DESC, id DESC
LIMIT 5;
```
`id` is the tie-breaker so the sort key is unique. With composite index `(created_on, id)` the DB jumps straight to the position and reads exactly 5 rows; cost per page is ~constant.
```java
sql.select(POST.ID, POST.TITLE, POST.CREATED_ON).from(POST)
   .orderBy(POST.CREATED_ON.desc(), POST.ID.desc())
   .seek(lastCreatedOn, lastId)
   .limit(5).fetch();
```
Oracle 11g lacks row-value comparison and `LIMIT`; jOOQ emulates: `created_on <= X AND (created_on < X OR (created_on = X AND id < Y))` with nested `ROWNUM`.

**Author's order of preference:** (1) narrow results with filters (small sets keep offset fine, better UX); (2) if still large and can't filter more: keyset. Trade-off: keyset allows only previous/next page, not jump to page N.

## jOOQ + Hibernate in one transaction (addendum)
```java
@Transactional
public void publish(Long postId) {
    Post post = em.find(Post.class, postId);       // Hibernate
    post.setStatus(PUBLISHED);
    em.flush(); // push changes before jOOQ reads
    dsl.insertInto(POST_STATS, POST_STATS.POST_ID).values(postId)
       .onConflictDoNothing().execute();           // jOOQ, same Spring connection
}
```
Spring Boot auto-configures `DSLContext` sharing DataSource and transaction. **Call `flush()` before jOOQ reads what Hibernate just modified** — jOOQ doesn't know the Persistence Context.

## Keyset on an API (addendum)
```text
GET /posts?limit=20
→ { "items": [...], "nextCursor": "MjAyNi0xMS0wOVQxMDowMHw0NTY3" }   // base64("createdOn|id")
GET /posts?limit=20&cursor=MjAyNi0xMS0wOVQxMDowMHw0NTY3
```
An opaque cursor lets you change the sort columns later without changing the API contract. Required index: `(created_on DESC, id DESC)`.
