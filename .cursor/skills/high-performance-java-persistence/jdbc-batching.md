# JDBC Batch Updates and Bulk Processing (Part I, ch. 3)

## Batch with PreparedStatement
**Rule:** Batch INSERT/UPDATE/DELETE with `PreparedStatement.addBatch()` / `executeBatch()`, never with string-concatenated `Statement` (only OK in tests; injection risk).

**Why:** One round trip per batch instead of per statement; bind parameters prevent SQL injection and let the plan be cached. PreparedStatement batching was faster than Statement batching on all DBs.

```java
PreparedStatement ps = connection.prepareStatement(
    "INSERT INTO post (title, id) VALUES (?, ?)");
for (int i = 0; i < 1000; i++) {
    ps.setString(1, "Post " + i);
    ps.setLong(2, i);
    ps.addBatch();
    if ((i + 1) % 30 == 0) ps.executeBatch(); // flush every 30 rows
}
ps.executeBatch();
```

**Batch size:** no formula, measure. Small batches already help, gain is non-linear; too big = long transaction and client memory. Rule of thumb **10–30**.

## Per-DB behavior
| DB | Behavior |
|---|---|
| Oracle | ignores batching for `Statement` / `CallableStatement`; only `PreparedStatement` batches |
| MySQL | driver sends statements one by one by default; set `rewriteBatchedStatements=true` (INSERT rewritten into multi-`VALUES`). Cost: no server-side prepared statements. To get generated keys the batch must be all INSERTs |
| SQL Server, PostgreSQL | work as expected |

## Bulk processing (one SQL replaces the batch)
**Rule:** If all rows get the same change, use a single bulk statement.
```sql
UPDATE post SET version = version + 1 WHERE ...;
DELETE FROM post_comment WHERE created_on < now() - interval '30 days';
```
**Why:** Uses indexes like a SELECT. Source benchmark: bulk update 9–58 ms, bulk delete 1–12 ms, ~10x faster than batching.
Batching still matters for application-level optimistic locking (read in one transaction, edit, write in another): each row has its own version → separate `UPDATE ... WHERE id=? AND version=?`.

**Pitfall:** Writes block writes in both 2PL and MVCC. A transaction modifying millions of rows holds locks for long → split into many small transactions (e.g. commit every 1000–5000 rows).

## Generated keys and batching
- `RETURN_GENERATED_KEYS` is only mandated for single statements. `getGeneratedKeys()` after `executeBatch()`: Oracle 11.2.0.4 no, Oracle 12.1.0.1 yes, SQL Server driver 4.2 no (throws), PostgreSQL 9.4-1201 yes, MySQL 5.1.36 yes.
- **Pitfall (Oracle):** `RETURN_GENERATED_KEYS` returns `ROWID`, not the id; pass the id column name/index.
- ID generation per DB: Oracle <12c sequence+trigger, 12c `GENERATED ALWAYS AS IDENTITY`; SQL Server `IDENTITY` (sequence since 2012); PostgreSQL `SERIAL/BIGSERIAL` (a sequence); MySQL only `AUTO_INCREMENT`.

**Fix: use a sequence.** Fetch the id first (`SELECT nextval('post_seq')` / `post_seq.NEXTVAL FROM dual` / `NEXT VALUE FOR post_seq`), assign it, then batch normally — independent of driver support for batch keys. Cost: one round trip per id; reduce by giving the sequence increment `N` (DB returns 1, N+1, 2N+1…; app hands out the N−1 ids in between) = Hibernate's pooled optimizer (see `identifiers-and-types.md`).

## Estimating the gain (summarizer addendum)
10,000 INSERTs at 1 ms network round trip: one by one → 10,000 trips ≈ 10 s; batch 30 → 334 trips ≈ 0.33 s; batch 100 → 100 trips ≈ 0.1 s. At 5–20 ms latency (different network zone) the gap multiplies.

## Bulk write decision table
| Approach | Use when | Note |
|---|---|---|
| Hibernate batch (`batch_size` + `order_inserts`) | entities in business flow, need optimistic locking | needs SEQUENCE, not IDENTITY |
| JDBC/jOOQ batch | thousands–hundreds of thousands of rows | MySQL needs `rewriteBatchedStatements` |
| bulk SQL (`UPDATE ... WHERE`) | same change to many rows | bypasses Persistence Context, 2LC and `@Version` |
| DB loaders (`COPY`, `LOAD DATA`) | millions of rows, ETL | fastest, least per-row error control |

## Checklist
- datasource-proxy log shows `Batch:True, BatchSize:30` for real, not just config.
- Big jobs commit in chunks to release locks.
- Bulk update on a table with a 2LC region → invalidate that region.
