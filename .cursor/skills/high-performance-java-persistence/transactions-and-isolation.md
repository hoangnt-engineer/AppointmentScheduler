# Transactions, Isolation and Concurrency Anomalies (Part I, ch. 6)

Most important chapter of Part I: isolation level names are the same across DBs but behavior differs a lot, and **no isolation level protects a business flow that spans several requests**.

## Atomicity
Changes are applied to tables/indexes/buffers immediately (not at commit), so rollback needs a before-image. DBs always block two transactions writing the same row (write-write conflict).
| DB | Rollback mechanism | Long-transaction consequence |
|---|---|---|
| Oracle | undo tablespace | undo grows |
| SQL Server | transaction log read backwards | log can't truncate, disk may fill |
| PostgreSQL | no undo; row versions live in the table, VACUUM cleans old ones | table bloat; 32-bit XID (~4 billion) can wrap around if VACUUM doesn't run |
| MySQL InnoDB | undo log in rollback segment | purge thread can't clean, huge undo log |

## Consistency
Constraints (types, length, NOT NULL, FK, unique, CHECK) are the real guard: app-level validation can't see concurrent requests from other servers (two servers both check "email not exists" then both INSERT; only a DB unique constraint stops it). Strict schema matters more with several writers.
**Pitfall (old MySQL modes):** out-of-range numbers clamped, strings truncated, invalid dates like `2015-02-30` stored, NOT NULL only checked for single-row inserts. Fix: `sql_mode='STRICT_ALL_TABLES'` in config file (`SET GLOBAL` is lost on restart).
CAP "consistency" is linearizability, not ACID consistency.

## Concurrency control: 2PL vs MVCC
`Serializable` = result equals running transactions one at a time (only fully safe level). Lower levels scale better but shift integrity responsibility to the application.
- **2PL (avoid conflicts):** shared (read) vs exclusive (write) locks at row/page/table level; lock escalation merges row locks into a table lock (less memory, less concurrency). Strict 2PL holds all locks until commit/rollback. Reads block writes and writes block reads. SQL Server uses 2PL by default at all levels.
- **Deadlock:** T1 holds A waits B; T2 holds B waits A. DB detects cycles in the wait graph and aborts a victim. Keep a consistent lock order (e.g. lock lower id first) in the data access layer.
- **MVCC (detect conflicts):** reads don't block writes, writes don't block reads; only writes block writes. Each reader sees a consistent snapshot built from old row versions. Serializable is harder (engine must analyze the schedule).

| DB | MVCC implementation |
|---|---|
| Oracle | never 2PL; snapshot by SCN (per statement or per transaction); old versions from undo; `SELECT FOR UPDATE` for explicit locks |
| SQL Server | default 2PL. `ALTER DATABASE ... SET READ_COMMITTED_SNAPSHOT ON` for MVCC Read Committed; `ALLOW_SNAPSHOT_ISOLATION ON` + `SET TRANSACTION ISOLATION LEVEL SNAPSHOT`; versions in tempdb version store |
| PostgreSQL | no 2PL; hidden `xmin`/`xmax` columns; UPDATE creates a new row version, old = dead tuple awaiting VACUUM; row locks `FOR UPDATE`, `FOR SHARE` |
| MySQL InnoDB | like Oracle (undo log); `LOCK IN SHARE MODE`, `FOR UPDATE` |

## The seven anomalies
- **Dirty write:** two transactions modify the same row before commit. Blocked by all DBs at all levels (write lock).
- **Dirty read:** reads uncommitted data later rolled back. Only Read Uncommitted allows. 2PL blocks via write lock; MVCC returns last committed version.
- **Non-repeatable read:** `SELECT quantity` → 7, other tx sets 5 and commits, re-read → 5. Prevented by Repeatable Read/Serializable, or explicit read lock (`FOR SHARE`) at Read Committed. JPA's Persistence Context gives application-level repeatable reads (same loaded object).
- **Phantom read:** `COUNT(*) WHERE post_id=1` → 3, other tx inserts and commits, re-run → 4. 2PL: range/predicate locks; MVCC: consistent snapshot (but may not abort T1 if T2 only inserted).
- **Read skew:** reads two tables at different moments (old `post.title` with new `post_details.updated_by`). Prevent with read locks on all tables, or MVCC at Repeatable Read/Serializable (per-transaction snapshot).
- **Write skew:** two transactions read the same rows, update **different** rows, together violate an invariant (two doctors both go off-call). No write-write conflict. Only prevented by read locks on both rows or true Serializable (2PL or SSI).
- **Lost update:** both read `quantity=7`; Bob sets 6, Alice sets 5 → should be 4. Happens at Read Committed (default for most DBs). Prevent with Repeatable Read + read locks (2PL), MVCC abort on changed version, optimistic locking with a version column, or simplest for counters: `SET quantity = quantity - 2`.

## Isolation levels: standard vs reality
SQL-92: Read Uncommitted (dirty, non-repeatable, phantom allowed), Read Committed (non-repeatable, phantom), Repeatable Read (phantom), Serializable (none).
Defaults: Read Committed on Oracle, SQL Server, PostgreSQL; Repeatable Read on MySQL. JDBC: `getMetaData().getDefaultTransactionIsolation()`, `setTransactionIsolation(...)`.

- **Read Uncommitted:** Oracle unsupported (driver throws); PostgreSQL silently runs as Read Committed; SQL Server (no read locks) and MySQL allow dirty reads. Little benefit on MVCC DBs.
- **Read Committed:** blocks dirty read/write; allows non-repeatable, phantom, read skew, write skew, lost update on all DBs. Oracle/PostgreSQL/MySQL: per-statement snapshot; a waiting second writer re-evaluates `WHERE` on latest data after the first commits and overwrites (how lost update happens). SQL Server 2PL: read locks held only for the statement; `READ_COMMITTED_SNAPSHOT` uses versions. MySQL at this level needs row-based binlog (no statement-based replication).
- **Repeatable Read:** Oracle unsupported. SQL Server (read locks held to end, no range locks): phantom possible, no write skew, no lost update. PostgreSQL (really snapshot isolation; aborts with "could not serialize access"): no phantom, write skew possible, no lost update. MySQL (snapshot from tx start, but UPDATE reads latest): no phantom, write skew and lost update possible.
- **Serializable:** Oracle's is snapshot isolation (write skew possible; no true serializable). SQL Server Serializable = 2PL (all blocked); its Snapshot level ≈ Oracle Serializable ≈ PostgreSQL Repeatable Read. PostgreSQL = SSI (tracks dependencies, aborts on risk; false positives possible → **application must retry**). MySQL = Repeatable Read + read locks on every selected row.

**Pitfall:** Don't trust names. PostgreSQL "Repeatable Read" is stronger than MySQL's; Oracle "Serializable" is weaker than PostgreSQL's. Read the matrix of your DB and write concurrent tests to verify.

## Durability
Undo isn't enough (holds uncommitted data, recycled). DBs flush a sequential **redo log** at commit (data pages/indexes need not be flushed each commit); on crash they replay it.
| DB | Mechanism | Relaxation (accept loss on crash) |
|---|---|---|
| Oracle | redo buffer, Log Writer flush at commit or when buffer full | – |
| SQL Server | transaction log (undo+redo) | delayed durability (2014+) |
| PostgreSQL | WAL | asynchronous commit (9.1+) |
| MySQL | redo log, two alternating files | `innodb_flush_log_at_trx_commit` |
Recommendation: keep synchronous flush; relax only if the business tolerates losing the last transactions and redo flush was measured as the bottleneck.

## Read-only transactions
`Connection.setReadOnly(true)` is a hint and must be called **before** the transaction starts.
| DB | Behavior |
|---|---|
| Oracle | server ignores hint; to enforce: autocommit off + `SET TRANSACTION READ ONLY` |
| SQL Server | not propagated; use a read-only DB account. `ApplicationIntent=ReadOnly` only routes to replica |
| PostgreSQL | writes throw; optimized and fewer false SSI aborts. `SET TRANSACTION SERIALIZABLE READ ONLY DEFERRABLE` waits for a safe snapshot, never aborts: great for long reports |
| MySQL | writes throw; InnoDB gives no transaction id to read-only tx (lighter) |

Replica routing: built-in driver support exists (MySQL `ReplicationDriver`, PostgreSQL `targetServerType=preferSlave` + `loadBalanceHosts`, SQL Server Availability Group via `ApplicationIntent`, Oracle Active Data Guard). Custom routing must decide **before** getting the connection → two DataSources (read-write and read-only), routed by the transaction manager's `readOnly` flag at service layer.

## Transaction boundaries
Connections start in auto-commit (each statement its own transaction): a transfer's debit can commit while the credit fails. Always declare boundaries, even for single-statement transactions.
```java
connection.setAutoCommit(false);
try {
    transferFunds(connection, from, to, amount);
    connection.commit();
} catch (SQLException e) {
    connection.rollback(); // never leave a tx hanging; release locks now
    throw e;
}
```
Evolution: DAO manages its own transaction (violates SRP) → template method passing `Connection` (rigid) → declarative annotation at service layer.

| Propagation | Meaning |
|---|---|
| `REQUIRED` (default) | join existing or create |
| `REQUIRES_NEW` | suspend current, run in new tx |
| `SUPPORTS` | join if exists, else no tx |
| `NOT_SUPPORTED` | suspend current, run without tx |
| `MANDATORY` | require existing tx else error |
| `NESTED` (Spring only) | savepoint |
| `NEVER` | error if a tx exists |
- Exceptions: default rollback on `RuntimeException`, commit on checked. Spring: `rollbackFor`; Java EE: `@ApplicationException`.
- Spring `@Transactional(readOnly = true)` propagates to the JPA provider (Hibernate skips flush and dirty checking) and the JDBC connection. Java EE has no such option.
- Per-transaction isolation works with Spring `JpaTransactionManager`; not with `JtaTransactionManager`/Java EE (set it on the DataSource).

**Distributed transactions (JTA / XA, 2PC):** global transaction coordinates several resources via a transaction manager. Prepare phase (all confirm ready) → commit (only if all confirmed, else rollback all; phase-2 failures are retried in the background or flagged for manual action). With a single resource the manager skips prepare (1PC optimization).

## Application-level transactions (long conversations)
A user opens a form, thinks for minutes, saves: each request is a separate DB transaction; holding a DB transaction across think time wastes connections, holds locks, and creates long MVCC version chains.
Example Serializable can't fix: 10:00 Alice reads quantity=7; 10:01 batch job restocks to 10 and commits; 10:03 Alice saves 6 (computed from stale 7) → restock overwritten. DB doesn't know the two transactions are related.

- **Pessimistic locking:** explicit shared/exclusive lock; use only in the **last** transaction of the flow, keep very short. Prevents non-repeatable read, lost update, read skew, write skew.
- **Optimistic locking:** no locks; a `version` column increments on each change (works because DBs always block dirty writes).
```sql
SELECT id, quantity, version FROM product WHERE id = 1;   -- quantity=7, version=1
UPDATE product SET quantity = 6, version = 2
WHERE id = 1 AND version = 1;   -- 0 rows affected if batch job bumped version → reload
```

## Decision table (summarizer addendum)
| Use case | Recommendation |
|---|---|
| plain CRUD, admin screens | Read Committed + `@Version` on edited entities |
| counters, balances, stock | atomic SQL (`SET qty = qty - ? ... WHERE qty >= ?`) or `SELECT ... FOR UPDATE` |
| multi-row rules (on-call roster, room double-booking) | true Serializable (PostgreSQL SSI, SQL Server 2PL) with retry, or lock a representative row, or unique/exclusion constraint |
| long report on PostgreSQL | `SERIALIZABLE READ ONLY DEFERRABLE` or replica |
| multi-request business flow | optimistic locking with version; never hold a tx across requests |
| DB write + message send | transactional outbox, not 2PC |

## Retry on conflict
PostgreSQL Serializable aborts, deadlocks (all DBs) and optimistic lock failures are "normal" failures: **retry the whole transaction**, not the failed statement.
```java
@Retryable(retryFor = {CannotAcquireLockException.class,
        ObjectOptimisticLockingFailureException.class},
        maxAttempts = 3, backoff = @Backoff(delay = 50, multiplier = 2))
@Transactional(isolation = Isolation.SERIALIZABLE)
public void bookRoom(BookingRequest req) { ... }
```
**Pitfall:** `@Retryable` must be **outside** `@Transactional` (proxy ordering), otherwise the retry runs in the already-broken transaction. Retry only idempotent operations.

## Monitoring and checklist
- Longest running tx (PostgreSQL `now() - xact_start` in `pg_stat_activity`; alert >30–60 s); deadlocks (`pg_stat_database.deadlocks`, `log_lock_waits`); serialization/optimistic-lock error rate per endpoint (spikes = contention hotspot); XID age (`age(datfrozenxid)`).
- Know your DB's default isolation and read its matrix; every form-edited entity has `@Version`.
- Services don't catch-and-swallow exceptions inside `@Transactional` (leaves tx rollback-only unnoticed).
- Checked exceptions needing rollback declare `rollbackFor`; no external network calls in transactions.
- Concurrent tests (two threads, `CountDownLatch`) for critical business rules.
