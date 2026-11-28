# Transactions (Chapter 7)

Transactions bundle reads and writes into a single logical unit (commit all or abort all) to simplify application error handling and concurrency.

## Concept

### What ACID Actually Means

Vendor implementations vary widely, making "ACID" largely a marketing label:
- **Atomicity**: Not about concurrency—it is **abortability** (rolling back partial work on crash, network drop, disk full, or constraint failure so retries are safe).
- **Consistency**: Application-level invariants (debits equal credits). Databases check only a subset (foreign keys, unique constraints); "C" was added mainly to complete the acronym.
- **Isolation**: Concurrent transactions do not step on each other. Ideal is serializable; defaults are almost always weaker.
- **Durability**: Committed data survives faults—though imperfect (SSDs can violate `fsync` on power loss, `30–80%` of SSDs develop at least one bad block within 4 years, and silent corruption replicates to backups/standbys).
- **Note**: "Consistency" has 4 distinct meanings in DDIA: replica convergence, consistent hashing, CAP linearizability, and ACID application invariants.

### Single-Object vs. Multi-Object Operations

Single-object atomic operations (increment, compare-and-set) are useful but not transactions (calling them "lightweight transactions" is misleading). Multi-object transactions are required to keep foreign keys valid, denormalized copies in sync, and secondary indexes aligned with base rows.

### Weak Isolation Levels

- **Read Committed** (default in `Oracle`, `PostgreSQL`, `SQL Server`):
  - **No dirty reads**: Never sees uncommitted writes. Implemented without read locks by retaining both old committed and new uncommitted values—readers see the old value until commit.
  - **No dirty writes**: Never overwrites uncommitted writes (avoids mixed partial updates like car sold to Bob while invoice names Alice). Implemented via row-level write locks held until commit.
  - Still vulnerable to **read skew** and **lost updates** (`42 + 1 + 1 = 43` when second write reads after first commits).

- **Snapshot Isolation & MVCC** (called `Repeatable Read` in `PostgreSQL`/`MySQL`, `Serializable` in `Oracle`):
  - Prevents **read skew** (e.g., viewing `$500` + `$400` = `$900` mid-transfer—transient for UI, fatal for backups, analytics, and integrity checks).
  - **Principle**: Readers never block writers; writers never block readers (writes still lock to block dirty writes). Read Committed takes a fresh snapshot per statement; Snapshot Isolation uses one consistent snapshot for the whole transaction.
  - **MVCC (`PostgreSQL`)**: Each transaction gets monotonically increasing `txid`; rows store `created_by` and `deleted_by` (`UPDATE` = delete + insert). Visibility skips changes from in-flight transactions at start, aborted transactions, and higher `txid`s. `VACUUM` garbage-collects dead versions.

### Preventing Lost Updates

Occurs on concurrent read-modify-write cycles (counters, JSON array edits, wiki saves).

| Mechanism | Example | Notes |
|---|---|---|
| Atomic write ops | `UPDATE counters SET value = value + 1 WHERE key = 'foo'` | Best when expressible; beware ORMs silently generating app-side read-modify-write |
| Explicit locking | `SELECT ... FOR UPDATE` | Needed for complex logic (game rules); easy to miss a lock in one code path |
| Automatic detection | DB aborts conflicting transaction, app retries | Supported by `PostgreSQL Repeatable Read`, `Oracle Serializable`, `SQL Server Snapshot` (**NOT** `MySQL InnoDB Repeatable Read`) |
| Compare-and-set | `UPDATE wiki_pages SET content = 'new' WHERE id = 1234 AND content = 'old'` | Pitfall: fails if `WHERE` reads from an old snapshot instead of latest committed state |
| Replication conflict resolution | Keep siblings and merge; commutative operations | Locks and CAS do not work across multi-leader setups; LWW loses updates |

### Write Skew & Phantoms

**Write skew** generalizes lost updates to *different* rows modified after reading a shared condition (e.g., two on-call doctors read `COUNT(*) = 2`, both set `on_call = false`, leaving zero doctors on call; also meeting room double-booking, moving distinct game pieces onto the same square, claiming duplicate usernames, concurrent double-spending).

- Not detected by `PostgreSQL Repeatable Read`, `MySQL Repeatable Read`, `Oracle Serializable`, or `SQL Server Snapshot`.
- **Phantoms**: Four of the cases above check for the *absence* of rows (`SELECT` returns empty), so `SELECT ... FOR UPDATE` has nothing to lock; a concurrent `INSERT` alters the query's search predicate.
- **Workarounds without Serializable**: `UNIQUE` / exclusion constraints (e.g., PostgreSQL range exclusion for room booking), explicit `FOR UPDATE` when rows exist, or **materializing conflicts** (pre-populating lockable time-slot rows—last resort, leaks concurrency logic into schema).

### Three Ways to Achieve Serializability

1. **Actual Serial Execution** (`VoltDB`, `Redis`, `Datomic`):
   - Single thread runs one transaction at a time with zero locks. Viable since ~2007 because active working sets fit in RAM and OLTP transactions are short.
   - Transactions must be submitted non-interactively as **deterministic stored procedures** (no network round trips mid-tx). Scale across cores via partitioning (1 thread/partition); cross-partition transactions plummet (`VoltDB` ~`1,000 cross-partition writes/s` regardless of cluster size).
2. **Two-Phase Locking (2PL)** (`MySQL InnoDB` and `SQL Server` `SERIALIZABLE`; **distinct from 2PC**):
   - Shared read locks and exclusive write locks held until commit; **readers block writers and writers block readers**.
   - Frequent deadlocks (DB aborts one side for retry); poor throughput and unstable tail latency (one slow tx stalls everyone).
   - Stops phantoms via **predicate locks**, approximated cheaply with **index-range locks** (locks broader index range—e.g., all hours for room 123; falls back to full table lock if no matching index exists).
3. **Serializable Snapshot Isolation (SSI)** (`PostgreSQL >= 9.1` `SERIALIZABLE`, `FoundationDB`):
   - Optimistic concurrency built on MVCC snapshot isolation: never blocks readers or writers; records read/write dependencies (`SIREAD` tripwire locks) and aborts at commit only if a transaction acted on an outdated premise (stale MVCC version read or concurrent write invalidated prior read).
   - High contention increases abort rates; keep read-write transactions short.

## Trade-offs

### Anomaly Prevention Matrix

| Anomaly | Prevented By |
|---|---|
| Dirty read | `Read Committed` and above |
| Dirty write | Almost all implementations (`Read Committed`+) |
| Read skew | `Snapshot Isolation` (MVCC) |
| Lost update | Some `Snapshot` DBs (not MySQL), or `FOR UPDATE`, or atomic writes |
| Write skew | `Serializable` only (or explicit row locks / constraints / materialized conflicts) |
| Phantom | `Snapshot` stops read-only phantoms; write-skew phantoms require index-range locks (`2PL`) or `Serializable` (`SSI`) |

### Serializability Implementations

| Approach | Locking/Blocking | Multi-Core Scaling | Key Constraints |
|---|---|---|---|
| Actual serial execution | None | 1 core per partition; cross-partition ~`1k writes/s` | Must fit in RAM; deterministic stored procedures; short tx |
| 2PL | Heavy (reads block writes and vice versa) | Limited by lock contention & deadlocks | Unstable tail latency; index-range locks needed |
| SSI | Optimistic (no read blocking) | Multi-core across non-conflicting tx | High abort rates under contention; requires retry logic |

## When to Use

| Use Case | Risk | Sufficient Isolation / Pattern |
|---|---|---|
| Standard UI displays | Slightly stale read | `Read Committed` |
| Reports, backups, integrity audits | Read skew | `Snapshot` (`Repeatable Read` in PostgreSQL) |
| Counters, inventory decrement | Lost update | `Read Committed` + atomic `UPDATE`, or version column |
| Check-then-act (bookings, shifts, balances) | Write skew, phantom | `Serializable` + retry, or unique/exclusion constraint, or explicit row locks |
| Unique registration (username/email) | Duplicates | `UNIQUE` constraint (safe at any isolation level) |
| Multi-worker job queue | Two workers grabbing same job | `SELECT ... FOR UPDATE SKIP LOCKED` |

### Database Defaults & True Serializability (Source Notes)

| Database | Default Level | True Serializable |
|---|---|---|
| `PostgreSQL` | `Read Committed` | `SERIALIZABLE` (`SSI`); application must retry SQLSTATE `40001` |
| `MySQL InnoDB` | `Repeatable Read` (no lost-update detection) | `SERIALIZABLE` (`2PL`; locks reads) |
| `Oracle` | `Read Committed` | None (`"Serializable"` is actually Snapshot Isolation) |
| `SQL Server` | `Read Committed` (locking, or snapshot if `RCSI` enabled) | `SERIALIZABLE` (`2PL`) |
| `MongoDB` | Multi-document tx use Snapshot | None |
| `DynamoDB` | No interactive transactions | `TransactWriteItems` (serializable over specified items) |
| `Redis` | Single-threaded atomic commands | `MULTI/EXEC` and Lua scripts execute serially |

## Pitfalls

- **Vendor naming confusion**: Standard SQL's `Repeatable Read` predates snapshot isolation (System R, 1975); `Oracle` calls snapshot `"Serializable"` while `PostgreSQL`/`MySQL` call it `"Repeatable Read"`. Know your specific database's actual guarantees.
- **Transaction retry hazards**: Lost commit acknowledgments cause duplicate execution on retry without idempotency; blind retries during overload worsen outages (cap attempts + exponential backoff); never retry permanent constraint errors; external side effects (emails) fire even if the DB rolls back; ORMs like `Rails`/`Django` do not auto-retry.
- **Long transactions**: Calling external HTTP APIs inside a transaction holds locks, stalls PostgreSQL `VACUUM`, and exhausts connection pools.
- **Checklist**: Audit all check-then-write paths for write skew; back critical invariants with DB constraints; implement backoff retries for deadlocks/`40001`; keep network calls outside DB transactions.
