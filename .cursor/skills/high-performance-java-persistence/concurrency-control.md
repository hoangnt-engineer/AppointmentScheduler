# Concurrency Control in Hibernate (Part II, ch. 16)

Every write takes an implicit row lock, so dirty writes never happen. This chapter covers what the DB doesn't handle: lost updates across requests, false conflicts, and explicit locks.

## Implicit optimistic locking with `@Version`
```java
@Version
private int version; // no setter
```
```sql
INSERT INTO post (title, version, id) VALUES ('JPA', 0, 1)
UPDATE post SET title = 'Hibernate', version = 1 WHERE id = 1 AND version = 0
```
Alice and Bob both load version 0; Bob commits (1 row); Alice's UPDATE affects 0 rows → `StaleStateException` → `OptimisticLockException` → rollback.
**Why a number, not a timestamp:** the clock can go backwards (NTP); precision varies (Oracle ns, SQL Server 100 ns, PostgreSQL and MySQL 5.6.4+ µs, old MySQL seconds → two updates in the same second share a timestamp).

### Cost: all-or-nothing → false conflicts
Alice edits title, Bob bumps likes, a batch job updates views: three different columns, one version → only the first wins. For write-heavy entities these are constant false conflicts. Two fixes:

**1. Split the entity by write responsibility:** move likes to `PostLikes`, views to `PostViews`, each with its own `@Version` and shared PK with Post (`@OneToOne @MapsId`). Concurrent writes no longer collide; same-column edits still conflict. Bonus: changing views only invalidates the `PostViews` 2LC entry. Cost: reading the whole aggregate needs a join.

**2. Optimistic locking without a version column:**
```java
@Entity
@OptimisticLocking(type = OptimisticLockType.DIRTY)
@DynamicUpdate
public class Post { ... }
// UPDATE post SET title = 'Hibernate' WHERE id = 1 AND title = 'JDBC'
```
| Type | WHERE contains | Use when |
|---|---|---|
| `VERSION` (default) | version column | most cases |
| `DIRTY` | only modified columns | write-independent columns in one table |
| `ALL` | all columns | can't add a version column |
| `NONE` | – | off |

**Pitfall — DIRTY/ALL with detached entities** (they compare against the load snapshot, which detached entities lack):
- `Session.update(detachedPost)` produces `UPDATE post SET likes=0, title='JPA', views=0 WHERE id=1`: no check, overwrites everything. `@SelectBeforeUpdate` doesn't help.
- `merge()` reloads the row and diffs against that fresh state, not what Alice originally saw; Bob's earlier change goes undetected.
Multi-request flows → use a numeric version column (travels with the entity) or keep the Persistence Context open across requests (extended).

## Explicit lock modes
| `LockModeType` | Behavior |
|---|---|
| `NONE` | default, only implicit optimistic |
| `OPTIMISTIC` | check version before commit |
| `OPTIMISTIC_FORCE_INCREMENT` | bump version before commit even if unchanged |
| `PESSIMISTIC_READ` | shared lock |
| `PESSIMISTIC_WRITE` | exclusive lock |
| `PESSIMISTIC_FORCE_INCREMENT` | exclusive lock + immediate version bump |
Work with `find`, `lock`, `refresh`, `Query.setLockMode()`.

| DB | PESSIMISTIC_READ | PESSIMISTIC_WRITE |
|---|---|---|
| Oracle | no read lock; Hibernate uses `FOR UPDATE` | `FOR UPDATE` |
| SQL Server | `WITH (HOLDLOCK, ROWLOCK)` | `WITH (UPDLOCK, HOLDLOCK, ROWLOCK)` |
| PostgreSQL | `FOR SHARE` | `FOR UPDATE` |
| MySQL | `LOCK IN SHARE MODE` | `FOR UPDATE` |

```java
Post post = em.find(Post.class, 1L, LockModeType.PESSIMISTIC_WRITE);
// SELECT ... FROM post WHERE id = 1 FOR UPDATE

em.lock(post, LockModeType.PESSIMISTIC_WRITE); // entity loaded earlier
// SELECT id FROM post WHERE id = 1 AND version = 0 FOR UPDATE
// (AND version = 0 also checks data wasn't changed)
```
JPA `lock()` takes only managed entities; Hibernate `session.buildLockRequest(...).lock(detached)` locks and reattaches a detached entity.

### Lock scope
- Default: only the specified entity. Author's preference: an entity query with a lock mode — `FOR UPDATE` applies to the whole SELECT so every row in the joined result is locked; `WHERE`/`JOIN` define the exact scope.
- Cascade lock needs `CascadeType.LOCK` and `setScope(true)`, only works on detached graphs, collections locked only if initialized. Over-locking hurts scalability.

### Timeout, NOWAIT, SKIP LOCKED
- **Always set a timeout:** hint `javax.persistence.lock.timeout` (ms); dialect converts units (Oracle 3000 ms → `FOR UPDATE WAIT 3`).
- `NOWAIT` (timeout = 0): PostgreSQL/Oracle `FOR UPDATE NOWAIT`; DBs without support silently ignore and wait; Oracle failure = `ORA-00054`.
- Timeout and NOWAIT both throw → unsuitable for work queues.
- **`SKIP LOCKED`** (Oracle 10g+, PostgreSQL 9.5+): skips locked rows, returns the rest. Hibernate: `LockOptions.SKIP_LOCKED` (−2) or `LockMode.UPGRADE_SKIPLOCKED`.
  Example (moderators picking pending posts): Alice `... WHERE status='PENDING' ... FOR UPDATE SKIP LOCKED` limit 2 locks ids 0,1; Bob same query limit 2 → 0 rows (first 2 locked & skipped, limit exhausted); Bob raises limit to 4 → skips 0,1, locks 2,3. The limit window must be wide enough since skipped rows still count; the book loops with increasing `maxResults`.
- **Pitfall (Oracle follow-on locking):** Oracle forbids `FOR UPDATE` with `DISTINCT`, `GROUP BY`, or ROWNUM pagination (`ORA-02014`). Hibernate then runs the query unlocked and locks each row with `SELECT id ... WHERE id=? AND version=? FOR UPDATE`. Combined with SKIP LOCKED, a row locked by another yields an empty second statement, which Hibernate misreads as a changed version → spurious `OptimisticLockException`. Since 5.2.1 follow-on locking is used only when truly needed (DISTINCT, GROUP BY, UNION, pagination with ORDER BY/OFFSET); disable with `LockOptions.setFollowOnLocking(false)`.

## `LockModeType.OPTIMISTIC`
Problem: Alice reads Post (content A) and thinks; Bob changes it to B and commits; Alice adds a `PostComment` "Agree with A" and commits. Each entity's own version check passes, so nobody notices. A read lock over Alice's think time would block it but kills scalability.
```java
em.lock(post, LockModeType.OPTIMISTIC);
// before commit: SELECT version FROM post WHERE id = 1
// newer version → OptimisticLockException: Newer version [1] of entity found in database
```
**Pitfall — race window:** the check is a separate SELECT; Bob can still commit after it but before Alice commits. Author suggests also taking `PESSIMISTIC_READ` at the end of the transaction so no one can modify the row until Alice finishes.

## `OPTIMISTIC_FORCE_INCREMENT`
Bumps the version of an unmodified entity; typical use: child changes must be reflected in the parent's (aggregate root) version.
```java
Repository repo = em.find(Repository.class, 1L, LockModeType.OPTIMISTIC_FORCE_INCREMENT);
Commit commit = new Commit(repo);
commit.getChanges().add(new Change("README.md", "0a1,5..."));
em.persist(commit);
// INSERT INTO commit ..., INSERT INTO commit_change ...
// UPDATE repository SET version = 1 WHERE id = 1 AND version = 0
```
Alice and Bob create commits on version 0; Bob commits first; Alice's UPDATE hits 0 rows → `StaleObjectStateException`, rollback. Commits apply sequentially. Unlike `OPTIMISTIC`, the guarantee comes from the UPDATE itself under the DB's isolation level, not a separate SELECT → no race window.

## `PESSIMISTIC_FORCE_INCREMENT`
```java
Repository repo = em.find(Repository.class, 1L, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
// SELECT ... FROM repository WHERE id = 1 FOR UPDATE
// UPDATE repository SET version = 1 WHERE id = 1 AND version = 0 (immediately)
```
Row already locked so the bump succeeds; second tx waits at `FOR UPDATE`, increments 1→2 and proceeds: both succeed in order, no exception. If the entity was loaded earlier unlocked and is stale, it fails at lock time (fail fast).
| | OPTIMISTIC_FORCE_INCREMENT | PESSIMISTIC_FORCE_INCREMENT |
|---|---|---|
| Blocks others | no | yes, until commit |
| Conflict detection | at commit (late) | at lock (early) or queues |
| Use when | low contention | high contention, retries expensive |

## Optimistic locking across two requests (addendum)
GET returns data + version (3); PUT sends version 3; `UPDATE ... WHERE id=1 AND version=3` hits 0 rows because Bob moved it to 4 → API returns **409 Conflict**, client reloads. The version must travel to the client and back; may use `ETag`/`If-Match` instead of a body field.

```java
// Spring Data JPA pessimistic lock with timeout
@Lock(LockModeType.PESSIMISTIC_WRITE)
@QueryHints(@QueryHint(name = "javax.persistence.lock.timeout", value = "3000"))
@Query("select a from Account a where a.id = :id")
Optional<Account> findForUpdate(@Param("id") Long id);
```

## Optimistic vs pessimistic decision table
| Situation | Choose | Why |
|---|---|---|
| rare conflicts, users edit via forms | optimistic `@Version` | blocks nobody, no lock across requests |
| frequent conflicts on a hot row (balance, flash-sale stock) | pessimistic in a short transaction, or atomic SQL update | optimistic makes most requests fail and retry |
| many workers pulling from a table queue | `FOR UPDATE SKIP LOCKED` | nobody waits |
| child changes must serialize on parent | `OPTIMISTIC_FORCE_INCREMENT` (low contention) / `PESSIMISTIC_FORCE_INCREMENT` (high) | aggregate root version is the sync point |
| locks across services/DBs | no DB locks: idempotency, saga, distributed lock with fencing token | |

## Checklist
- Every pessimistic lock has a timeout.
- Lock multiple rows in a consistent order (e.g. ascending id) to avoid deadlock.
- API returns 409 on optimistic failure so clients know to reload.
- Retries bounded with backoff, only for operations safe to repeat.
