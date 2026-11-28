# Caching (Part II, ch. 15)

Cache = nearby copy of data. The farther from the DB, the more work it skips (disk, network, joins) but the harder to keep consistent.

## Cache layers
| Type | Consistency | Saves | Limit |
|---|---|---|---|
| DB cache | absolute (ACID) | disk I/O | still network + joins, single node |
| Hibernate 2LC | depends on strategy, can be strong | entity-by-id load queries | stores rows, not aggregates |
| App cache (Redis) | you synchronize | whole DB + network | hard to keep consistent |

## Synchronization strategies
| Strategy | Mechanism | Note |
|---|---|---|
| Cache-aside | app checks cache; miss → read DB → fill; on write update DB and cache | mixes cache and business logic; move into AOP interceptor |
| Read-through | app asks only cache; cache loads on miss | – |
| Write-invalidate | write DB, evict entry | safest without XA |
| Write-through | write DB and cache | real sync needs XA/2PC (expensive); alternative: soft lock hides entry until DB commit |
| Write-behind | queue changes, write DB later in batches | when strong consistency isn't needed; the Persistence Context is write-behind |

## DB caches
| DB | Components | Advice |
|---|---|---|
| Oracle | buffer pool, shared pool (parsed SQL, metadata, sequences), large pool, result cache (`RESULT_CACHE` hint) | on Unix use direct I/O to avoid double caching (OS + buffer pool); automatic memory management |
| SQL Server | 8 KB-page buffer pool, as much RAM as possible | 2014 can extend buffer pool to SSD |
| PostgreSQL | `shared_buffers` 8 KB pages, clock-sweep (usage count); relies on OS cache (LRU) | don't oversize: ≈ working set, leave RAM for sort, hash, index creation, vacuum |
| MySQL | buffer pool, LRU page list | `innodb_buffer_pool_size` ideally fits all data + indexes; Linux: `innodb_flush_method=O_DIRECT` to avoid double caching |
DB cache is necessary but insufficient: one node, network cost remains, aggregates need many joins, DB is still a single point of failure.

## Application-level cache
DB response time depends on load (e.g. a crawler bot spike slows DB and hurts search ranking); a cache lookup is O(1) and load-independent; it also allows read-only mode during DB maintenance.
- **Cache aggregates** (forum Post root + Board, Tag, PageViews, SocialMediaCounters, Comments, UserVotes) without Cartesian product: one query joining to-one (Board) + Tag; secondary query for UserVotes; secondary (paginable) query for Comments.
- **Sync per business need:** PageViews/SocialMediaCounters don't need instant accuracy (periodic batch update); Comments need read-your-writes; some transactions should bypass the cache and read the DB.
- **Synchronous update:** Redis/Memcached usually lack XA. Either evict (never read stale, cost one miss) or update after commit (tiny window where others read stale).
- **Async update via CDC** (eventual consistency, or many consumers: cache, Spark, warehouse). Capture options: timestamp column (deletes only with soft delete); triggers (slow every write; concerning with a single master); transaction-log reading (no write overhead, async; log format changes between versions). Tools: PostgreSQL logical decoding (9.4+), MySQL binlog, SQL Server CDC (2008+), Oracle GoldenGate, LinkedIn Databus.
- **Pitfall — denormalization ripple:** if each cached Post embeds Tag objects, renaming a Tag updates thousands of entries. Embed only immutable data or data owned by the root (its Comments, UserVotes); for shared entities (Tag, Board) store ids and resolve names on read.

## Hibernate 2LC
- L1 (Persistence Context): per Session, not thread-safe, lost on close; app-level repeatable reads.
- L2: per `SessionFactory`, thread-safe, shared; read-through and write-through with no data-access code change. Providers: Ehcache, Infinispan, Hazelcast.
- It doesn't store aggregates: entities stored disassembled (close to a row); collection and query caches store only ids. Not a replacement for an app cache.
- Biggest win: with master-slave, read-write transactions must run on the master; 2LC reduces entity-load queries on the master.

### Enable
```properties
hibernate.cache.use_second_level_cache=true   # already true by default, not enough
hibernate.cache.region.factory_class=org.hibernate.cache.ehcache.EhCacheRegionFactory
# without a region factory Hibernate uses NoCachingRegionFactory: caches nothing
```
```java
@Entity
@Cacheable // JPA: not enough
@org.hibernate.annotations.Cache(usage = CacheConcurrencyStrategy.READ_WRITE)
public class Post { ... }
```

### How entries are stored
- **Entity:** key = (entity name, id, id type, tenant); value = disassembled state array, subclass, version, timestamp. `@ManyToOne` stores the FK value.
- **Entity reference** (`hibernate.cache.use_reference_entries=true`): stores the object itself; only for `@Immutable` entities with no associations.
- **Collection:** region e.g. `Post.comments`, value = array of child ids. Child entities must also be cached or each id becomes a query.
- **Query:** off by default (`hibernate.cache.use_query_cache=true`) and each query needs `setCacheable(true)` or hint `org.hibernate.cacheable`. Key = SQL + params + pagination; value = timestamp + id list.

## Four concurrency strategies
**READ_ONLY** — immutable data only. Insert: cached immediately (with sequence). Update: `UnsupportedOperationException: Can't write to a readonly object`. Delete: allowed (entry removed). **Pitfall:** Hibernate 5.1.0 let you remove elements from a READ_ONLY collection without invalidating the collection entry → later `EntityNotFoundException`. Always mark entity and collections `@Immutable`.

**NONSTRICT_READ_WRITE** — read-through only: insert not cached until first read. Update: evict at flush and again after commit; no locking, so a small window reads stale data between DB commit and eviction. Only for rarely changing data (frequent changes = all misses).

**READ_WRITE (soft lock)** — each entry is an *Item* (state, version, timestamp; only Sessions started after the timestamp read it; overwritable only by a newer version) or a *Lock* (replaces Item while entity is being modified/deleted; other sessions see Lock → read DB; not overwritable unless newer version or Lock expired). Flow: tx flush → Item→Lock; other tx sees Lock and reads DB; after commit Lock→Item (new version).
**Pitfall:** rollback leaves the Lock until timeout (Ehcache default 120 s, `net.sf.ehcache.hibernate.cache_lock_timeout`); during that time every read of the entity hits the DB. With many writes/rollbacks (e.g. frequent optimistic lock exceptions) READ_WRITE is inefficient.

**TRANSACTIONAL** — requires a JTA transaction manager (app server, Bitronix, Atomikos, Narayana). Cache updated synchronously, changes visible to the current tx only until commit, rolled back with the DB. Ehcache modes: `xa_strict` (cache is an XAResource in 2PC; consistent even on app crash, costs 2PC) and `xa` (Synchronization callbacks, allows 1PC optimization, faster; a crash between DB commit and cache update can desync — add `@Version` so stale data can't cause lost update). Most distributed cache providers don't support TRANSACTIONAL.

| | READ_ONLY | NONSTRICT_READ_WRITE | READ_WRITE | TRANSACTIONAL |
|---|---|---|---|---|
| Consistency | immutable | eventual, stale window | strong via soft lock | strong |
| Insert | cached now (sequence) | cached at first read | cached now (sequence) | cached now (sequence) |
| Update | throws | evict twice | Lock then new Item | write directly, hidden until commit |
| Rollback | – | entry already evicted | Lock stuck until timeout | cache rolls back |
| Needs JTA | no | no | no | yes |
| Use when | immutable data + `@Immutable` | rarely changed, stale OK | consistency, few writes/rollbacks | balanced read/write, many rollbacks |

**Pitfall:** with IDENTITY the id exists only after INSERT, so the entity isn't cached at insert, in every strategy — another reason to prefer SEQUENCE.

## Query cache invalidation
`UpdateTimestampsCache` stores each table's last-update time:
- Flushing a change on `post` pre-invalidates the table: timestamp = now + timeout (default 60 s); during this, cached queries on `post` run SQL.
- New results are re-cached without updating the result timestamp.
- Commit: table timestamp = commit time.
- The next Session sees the table newer than the cached result, runs SQL and stores with current timestamp.
Consequence: **any change to a table invalidates every cached query reading it.** Native UPDATE is worse: Hibernate doesn't know which table changed and clears the whole query cache unless you call `addSynchronizedEntityClass(Post.class)`. Query cache returns entities only (no DTOs); worth it only for rarely changing data.
**Verify:** `hibernate.generate_statistics`, `getSecondLevelCacheStatistics(region)`; high hits good, high misses = cache doesn't help.

## Where to put the cache (addendum)
| Need | Layer | Sync |
|---|---|---|
| reference data (countries, config, categories) | 2LC READ_ONLY or in-memory (Caffeine) | almost never changes; restart or TTL |
| read-heavy, rarely written entity needing consistency | 2LC READ_WRITE | Hibernate soft lock |
| very hot page/aggregate (product page) | Redis cache-aside | delete key after commit, or CDC |
| counters, view counts | Redis `INCR`, flush to DB periodically | eventual |
| public API responses | HTTP cache, CDN | TTL, ETag |

**Cache stampede (beyond the book):** a hot key expires, thousands of requests miss and hit the DB. Mitigate with TTL jitter, single-loader/request coalescing (Caffeine `refreshAfterWrite`, serve stale), refresh before expiry.

**Evict after commit, not inside the transaction:**
```java
@Transactional
public void updateProduct(ProductUpdate cmd) {
    Product p = repo.findById(cmd.id()).orElseThrow();
    p.apply(cmd);
    events.publishEvent(new ProductChanged(p.getId()));
}

@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
void evict(ProductChanged e) { redis.delete("product:" + e.id()); } // only after DB commit
```
Evicting before commit lets another request reload the old value just before commit (same window as NONSTRICT). For no-lost-events guarantees see CDC/outbox.

**Measure:** hit ratio per region/key group (<80% → reconsider caching); evictions and entry counts (constantly evicting region = too small or too volatile); for READ_WRITE, reads hitting a Lock.
