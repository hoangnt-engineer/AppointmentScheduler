# Recurring Patterns Across Designs

Chapter numbers refer to the 25 designs (05-29). "(applied)" = not presented by the book there, but reasonable to mention in an interview. Always state the pitfall (last column): that separates senior from junior.

## Data partitioning and load
| Pattern | Where used | How / why (pitfall) |
|---|---|---|
| Consistent hashing | 06, 07, 10, 18, 25 | Partition data/load; add/remove node moves ~1/N keys. Few vnodes -> skew (100 vnodes ~10%, 200 ~5%); hot keys still land on one node |
| Hash sharding | 07, 13, 24 | Even spread, query by one key (user_id, channel_id). Range queries scatter-gather; changing shard count without consistent hashing moves nearly all data |
| Range sharding | 21, 26 | Range scans (time, score). Newest range becomes hotspot; rebalance when skewed |
| Business key / shard map | 14, 16, 23 (hotel_id), 24 (user_id) | Each request touches one shard; directory allows moving single keys. Shard map is SPOF unless replicated/cached; skewed keys (huge hotel) |
| Geohash / quadtree / S2 | 17, 18, 19 | 2D -> 1D so normal indexes work. Cell-boundary errors: also query 8 neighbors; close points may not share a prefix |
| Secondary index local/global | 24, 25, 07 (applied) | Query by non-shard-key. Local: reads hit all partitions. Global: writes update two places, async -> index lag |
| Snowflake / time-ordered ID | 08, 09, 13 | Unique, sortable, generated locally. Clock moving backwards -> duplicates; duplicate worker ids on auto-deploy |

## Messaging and data flow
| Pattern | Where used | How / why (pitfall) |
|---|---|---|
| Message queue decoupling | 11, 12, 15, 20, 21, 22, 24, 27 | Absorb spikes, retry, scale sides independently. Queue only shifts work; at-least-once -> consumers must be idempotent |
| Fan-out on write / read | 12, 13, 18 | Distribute content to many recipients. Celebrities explode write fan-out; hybrid: push normal users, pull celebrities |
| Backpressure | 20 (consumer pull), 21, 22 | Consumer pulls at own pace or producer slowed when buffer full. Unbounded buffer turns slowness into OOM; monitor consumer lag |
| Outbox | 23, 27, 28 (applied) | Write event row in same DB txn, relay pushes to queue. Relay may duplicate; clean table periodically |
| CDC | 23 (Debezium -> Redis), 24 (applied) | Sync DB to cache/search/warehouse from WAL/binlog without code change. Target lags; schema change can break connector; order only per key |
| Dead letter queue | 27, 11 (applied) | Isolate repeatedly failing messages. Unwatched DLQ = silent loss; needs alerts + redrive tool |
| Event sourcing + immutable log | 20, 28, 29 | Replay, audit, determinism; state = apply events. Replay slow -> snapshots; event format needs versioning |
| CQRS | 28, 29 (market data, reporter) | Separate write and read models synced via events. Read side lags; need read-your-writes where it matters |
| Snapshot + replay | 14 (weekly trie), 22, 28, 29 | Load snapshot then replay later log. Snapshot must be consistent with log position; store offset with snapshot |
| Watermark + time windows | 21, 22 | Aggregate by event time with late events. Long watermark = more exact but later; very late events need reconciliation |

## Fault tolerance
| Pattern | Where used | How / why (pitfall) |
|---|---|---|
| Retry + exponential backoff + jitter | 11, 24, 27 | Transient errors (timeout, 503). No jitter -> thundering herd; multi-layer retries multiply (retry storm); retry only idempotent ops |
| Circuit breaker | 11, 27 (applied; PSP calls) | Stop calling a failing dependency to let it recover. Too sensitive opens on stray errors; no half-open state never closes |
| Bulkhead | 11 (queue per channel), 15 (applied) | Isolate resources per dependency/customer type. Too fine = waste; shared pool still spreads failure |
| Hedged requests | 07, 25 (applied) | Read slower than p95: send to another replica, take first. Adds load; reads/idempotent only; cap at few % |
| Heartbeat + timeout | 13 (5 s / 30 s), 20, 25 (15 s) | Detect dead nodes/clients. Short timeout -> flapping/rebalance; long -> slow detection |
| Gossip + hinted handoff + Merkle tree | 07 | Leaderless cluster: spread state, write on behalf of dead node, anti-entropy after long failure. Gossip slow in huge clusters; Merkle tree recompute on heavy change |
| Leader election (Raft, ZooKeeper, etcd) | 20, 25, 28, 29 | Exactly one coordinator (controller, primary, active matching engine). Split brain: use term/fencing token to reject old leader |
| Raft / quorum | 07, 25, 28, 29 | Safe replication needs majority alive. 4 nodes tolerate no more than 3; place nodes in different AZs |
| Replication + ack level | 07, 20 (ISR), 25 | ack=0/1/all, sync vs async. Async loses last writes on failover; low min.insync.replicas makes ack=all meaningless |

## Cache and content delivery
| Pattern | Where used | How / why (pitfall) |
|---|---|---|
| Cache-aside (Redis) | 09, 12, 17, 23, 26 | App reads cache, miss -> DB -> fill. Stampede on hot-key expiry; stale data if DB updated without invalidating |
| Write-through / write-behind | 23, 26, 07 (memtable + WAL) | Write-through: sync cache + DB. Write-behind: cache first, async DB. WT slows writes; WB loses data if cache dies without WAL/replica |
| CDN + object storage | 15, 16, 19, 25 | Large static content near users. CDN cost huge (YouTube ~150,000 USD/day); only popular content on CDN |
| Pre-signed URL / direct upload | 15, 16, 25 | Large uploads bypass API server. Leaked URL usable until expiry; abandoned multipart costs money without lifecycle rule |
| Downsampling + tiered storage | 21 (7 d raw, 30 d 1 min, 1 y 1 h), 24 | Recent = detailed/fast tier, old = aggregated/cheap tier. Aggregation loses detail permanently; multi-tier queries slow |

## Consistency and transactions
| Pattern | Where used | How / why (pitfall) |
|---|---|---|
| Idempotency key + unique constraint | 23, 27, 28 (and every queue consumer) | Prevent duplicate processing on retry/double click. Server-generated keys change on retry; client must generate and persist across retries |
| Optimistic / pessimistic lock | 23, 28 | Contention for last room / balance. Optimistic fails often under high contention; pessimistic -> deadlock, long locks |
| Saga / TC/C instead of 2PC | 23, 27, 28 | Consistency across services/shards. Users see intermediate states; compensating txns must be idempotent and always succeed |
| Reconciliation | 22, 27, 29 | Detect drift vs external systems or stream vs batch. End-of-day only = late detection; needs a repair process, not just a report |

## Specialized techniques
| Pattern | Where used | How / why (pitfall) |
|---|---|---|
| Rate limiter | 05, 09, 11, 24, 29 | Abuse protection. Non-atomic counting -> race; decide fail-open vs fail-closed when Redis is down |
| Bloom filter | 07, 09, 10 | Cheap "seen before?" with false positives. Cannot delete (except counting bloom); false positive rate rises fast when full |
| Block chunking + hash dedup | 15, 16 (4 MB blocks), 25 | Large rarely-changed files: send changed parts, don't store duplicates. Client-side encryption defeats cross-user dedup; tiny blocks bloat metadata |
| Erasure coding vs replication | 25 | High durability at low storage cost. EC (8+4) costs CPU, slow reads on rebuild; poor for hot read-heavy data |
| Trie with precomputed top-k | 14 | Fast prefix suggestions. Per-query updates too costly; rebuild periodically from logs |

## Using this for an unfamiliar prompt
- Classify the prompt: read-heavy, write-heavy, real-time, location, money, or large storage.
- Pick the matching patterns as the skeleton; find the prompt's own hard part (celebrity, double booking, order sequencing) and deep dive there.
- For each pattern you add, name its pitfall.
