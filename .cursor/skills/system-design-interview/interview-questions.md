# Interview Questions (condensed)

Good answers have three parts: option, number or example, trade-off. Chapter numbers (ch.N) point to the designs.

## Framework and estimation
- How to split 45 min? -> Requirements 3-10, high-level design 10-15, deep dive 10-25, wrap-up 3-5. Draw nothing before requirements and scale are fixed. Deep dive on 2-3 hardest components.
- Estimate QPS/storage for a Twitter-like service? -> From DAU and behavior: 150M DAU x 2 tweets = 300M/day / 10^5 s ≈ 3,500 write QPS, peak ~7,000; reads 10-100x writes; 10% tweets with 1 MB media ≈ 30 TB/day. State assumptions, round aggressively.
- No numbers given? -> Propose grounded assumptions and confirm. If the estimate does not change the architecture (payment = 10 TPS), say so and shift focus to correctness.
- Why peak, and how much? -> Design for peak: 2-5x average. Book uses 2x (crawler, autocomplete), 5x (ad click, Maps, exchange). Special events 10-100x need queues/virtual queues/rate limits.
- What to say in the wrap-up? -> 30 s summary, remaining bottleneck and 10x plan, failure handling (node, partition, third party), operations (metrics, alerts, deploy/rollback). No brand-new ideas.

## Scaling and data
- Why is hash % N bad? Virtual nodes? -> Changing N remaps most keys (cache-miss storm). Consistent hashing moves ~1/N keys. Vnodes even out skew (~10% at 100, ~5% at 200) and weight stronger servers.
- Pick a shard key? -> High cardinality, even distribution, most queries touch one shard (hotel_id for booking, user_id for email, channel_id for chat). Avoid monotonic keys (timestamp) with range sharding.
- Hot partition (celebrity, big hotel)? -> Measure first. Hot reads: multi-layer cache, replicate hot key. Hot writes: random suffix on key (write sharding, ch.26) and merge on read. Fan-out: change strategy for the hot group (pull for celebrities, ch.12). Ch.22 adds aggregation nodes for hot ads.
- Reshard without downtime? -> New shard, bulk copy, catch up via CDC or dual write, verify counts/checksums, shift routing gradually with a way back. Use many logical partitions up front (16,384 slots like Redis Cluster) so only slots move.
- Local vs global secondary index? -> Local: single-partition writes, reads scatter-gather. Global: sharded by indexed field, fast reads, writes touch two partitions and are usually async (index lag). Local if reads by index are rare.
- SQL or NoSQL? -> Answer by access pattern, not "NoSQL scales": transactions/constraints -> SQL; heavy writes by key+time -> wide-column. State what you lose (joins, multi-row txns / manual sharding). Hotel (ch.23) has only 73M rows: relational suffices.
- Replica lag, user doesn't see own write? -> Read-your-writes: read from primary for a short window (cookie, ~10 s), or write returns log position (LSN) and read only caught-up replicas, or always read own data from primary. Alert on lag.
- Snowflake layout and limits? -> 1 sign + 41 timestamp (~69 y) + 5 datacenter + 5 machine + 12 sequence (4,096/ms/machine). Risks: clock going backwards (NTP, refuse to issue), unique worker ids (ZooKeeper/etcd), ID leaks creation time.

## Caching
- Cache-aside vs write-through vs write-behind? -> Cache-aside: read cache, miss -> DB -> fill; on write update DB then delete cache. Write-through: sync both, always fresh, slower writes. Write-behind: fastest writes, may lose data. Default cache-aside; write-behind only with WAL or tolerable loss.
- Cache stampede? -> Hot key expires and all requests hit DB. Single-flight/lock reload, refresh-ahead, TTL jitter, pre-warm cache before cold start.
- Invalidate or update cache on write? -> Usually delete (updates race). Write DB first, delete cache after, TTL as safety net; stricter: CDC-driven invalidation (Debezium, ch.23). State staleness window.
- Redis key too hot for one node? -> More nodes don't help (one key, one node). Local in-app cache with short TTL, replicate key as key#1..N and read random copy, read from replicas; split hot counters and sum on read.
- Update CDN content without waiting for TTL? -> Version in the URL (app.v42.js/content hash). Invalidation API is slow, costly, not instant at all edges. Dynamic: short TTL + stale-while-revalidate. CDN cost matters (YouTube ~150,000 USD/day, ch.15).

## Messaging
- How does a queue get high throughput and retention? -> Sequential append to segmented WAL using OS page cache (hundreds of MB/s), batching at producer/broker/consumer, zero-copy, consumers pull by offset and can replay within retention (ch.20: 2 weeks).
- ACK 0, 1, all? -> 0: no wait, may lose. 1: leader wrote, lost if leader dies before replication. all: all ISR, safest/slowest; needs min.insync.replicas (e.g. 2 of 3) or it degrades to 1. Metrics use 1, money uses all.
- At-most / at-least / exactly-once? -> Commit offset before processing = at-most; after = at-least (consumer idempotent). Exactly-once in practice = at-least-once + dedup/idempotency, or Kafka transactions when source and sink are both Kafka.
- Kafka ordering? -> Per partition only; use user/order as key. Order breaks on partition count change, producer retries with many in-flight requests without idempotent producer, or parallel processing of one partition. Don't demand global order.
- Consumer lag keeps growing? -> Find cause: slow downstream, producer burst, hot partition. More consumers help only up to partition count. Batch DB writes. If downstream DB is overloaded it is real backpressure: slow producers or accept delay.
- DB write + event without dual-write inconsistency? -> Outbox: business row + outbox row in one transaction; relay (polling or CDC) publishes to Kafka. Relay may duplicate -> idempotent consumers by event id. At-least-once without 2PC.
- Notification system never loses messages? -> Notification log, retries, separate queue per channel (push/SMS/email), dedup by event id (exactly-once impossible), rate limit per user, monitor queue depth. Ch.11: 10M push, 1M SMS, 5M email/day.
- Kafka or RabbitMQ/SQS? -> Kafka = log (retention, many consumer groups, replay, throughput, per-partition order): event streams, CDC, analytics. RabbitMQ/SQS = queue (delete after ack, flexible routing, per-message retry/delay): background jobs. Ch.27: queue for one receiver, Kafka for many.
- Late events in ad click aggregation? -> Event-time windows with watermark (longer = more exact but later); very late events fixed by end-of-day reconciliation of stream vs batch on raw data. Ch.22: 10,000 QPS, peak 50,000, Kappa.

## Consistency and transactions
- W + R > N? -> Read and write sets overlap in at least one up-to-date node. Common N=3, W=R=2. Fast reads: R=1, W=N; fast writes: W=1, R=N. W+R <= N = eventual consistency.
- Vector clocks? -> Each version carries [server, counter] list. If all counters of Y >= X, X is an ancestor (no conflict); otherwise siblings -> conflict, client reconciles. Cost: complex clients, growing lists (truncate).
- Merkle tree? -> Anti-entropy: compare root hashes, descend into differing children to the mismatched bucket; sync cost proportional to differences (Dynamo-style KV, ch.07).
- Prevent double-booking a hotel room? -> Two layers: double click -> idempotency key (reservation_id) + unique constraint; two users on last room -> optimistic lock with version column or CHECK constraint (fits ~3 TPS). Pessimistic (SELECT FOR UPDATE) deadlocks/doesn't scale. 10% overbooking: total_reserved + n <= 110% x total_inventory.
- Optimistic vs pessimistic? -> Optimistic: version check on write, retry on failure, good for low contention (under high contention only one of N wins per round). Pessimistic: lock first, right for high contention but long locks/deadlocks. Use version numbers, not timestamps (clock skew).
- Why avoid 2PC across microservices? -> Locks held across both phases (slow), coordinator SPOF (dies after prepare -> participants stuck), needs XA support that PSPs/external services lack. Use Saga or TC/C and accept intermediate states.
- TC/C vs Saga? -> TC/C: Try reserves, Confirm/Cancel; steps can run in parallel; business-level compensation. Saga: sequential local txns, compensating txns in reverse order. Saga for clear ordering, TC/C for low latency. Both: persist progress, idempotent compensation.
- Payment exactly-once? -> Exactly-once = at-least-once (retry) + at-most-once (idempotency). Client key + unique-constraint insert; duplicates return the old result; pass same key to the PSP; failures beyond retries go to DLQ.
- CQRS: when worth it? -> Separate write (rules/events) from read (views per screen, async). Worth it when read/write shapes or loads differ greatly (ch.28). Cost: stale reads -> handle read-your-writes.
- Event sourcing: gains and costs? -> Gains: full audit, state at any time, determinism, fix bugs by replaying with corrected code. Costs: slow replay -> snapshots, event schema versioning, need separate read views. Fits wallet (28) and exchange (29), not plain CRUD.

## Real-time
- Chat: why WebSocket, message ordering? -> Server must push; polling wastes, long polling struggles when sender/receiver are on different servers. WebSocket is bidirectional over 80/443. Order with a per-channel incrementing message ID, not created_at.
- Online status without flapping? -> Heartbeat every 5 s; offline only after 30 s without one. Friends get status via pub/sub (channel per friend pair). Big groups (e.g. 100,000 members): fetch status only on open/refresh.
- Nearby friends: Redis pub/sub bottleneck? -> CPU, not memory: ~200 GB memory (2 servers) but 14M pushes/s needs ~140 servers. Channels sharded by consistent hashing with service discovery holding the ring; resizing moves many channels, do it off-peak.
- Scale WebSocket gateways to tens of millions? -> ~10 KB/connection, hundreds of thousands per server -> tens of servers for 10M. Gateway only holds connections; user-to-server mapping in Redis/service discovery; messages routed via pub/sub or queue; L4 LB with long idle timeout; drain on deploy, client reconnect with jittered backoff.
- Long polling, SSE, WebSocket? -> Long polling: works anywhere, costly, hard to detect departed clients. SSE: one-way over HTTP, auto-reconnect (feeds, prices). WebSocket: bidirectional (chat, games, navigation). Ch.19 chose WebSocket over SSE for two-way and rejected mobile push (iOS payload limit 4,096 bytes).

## Storage
- Sync large files in Drive? -> 4 MB blocks, compress, encrypt, upload only changed blocks (delta sync), dedup by block hash; metadata in relational DB for strong consistency; change notification via long polling; conflict: first version wins, second saved as conflict copy.
- Erasure coding 8+4 vs 3 replicas? -> EC tolerates 4 node failures, 50% overhead, ~11 nines, but CPU cost and slow rebuild reads. Replication: 200% overhead, ~6 nines, fast reads. Hot data replicate, cold data EC.
- Block vs file vs object storage? -> Block: raw disk to one machine, lowest latency (DB/VM). File: shared directory tree over network (NFS). Object: immutable objects over HTTP API, near-infinite scale, cheap, no partial edits, higher latency. Ch.25 separates metadata from data.
- Large mobile upload on flaky network? -> API issues pre-signed URL; client uploads directly to object storage in multipart (1.6 GB = 8 x 200 MB, ch.25), retries only failed parts, parallel; completion event triggers size/type check and virus scan; lifecycle rule cleans abandoned uploads.
- How does a TSDB compress; why not MySQL for metrics? -> Delta-of-delta timestamps (10 s interval ≈ 4 bits vs 32), XOR for values, downsampling (raw 7 d, 1 min 30 d, 1 h 1 yr). MySQL needs index per tag, awkward moving averages, can't sustain ~10M metrics' continuous writes.
- Hot / warm / cold tiering? -> Measure access first (85% of metrics queries within last 26 h, ch.21; 82% of email reads under 16 days, ch.24). Hot SSD/cache, warm normal disk, cold cheap object storage; auto-move by age; mind retrieval cost and minutes-to-hours latency.

## Case-study specifics
- Token bucket vs sliding window counter? -> Token bucket: allows bursts up to capacity, two params, tiny memory. Sliding window counter: current window + weighted overlap of previous, smooths boundary spikes, error ~0.003% (Cloudflare). Sliding window log: exact but stores every timestamp.
- Distributed rate limiter race? -> Two requests read 3, both write 4 (should be 5). Fix with atomic Lua script in Redis or sorted set; share one Redis rather than sticky sessions; decide fail-open vs fail-closed.
- URL shortener: hash vs base62; 301 vs 302? -> base62 on a unique ID: no collisions but next code guessable. Hash: fixed length, hard to guess, needs collision handling (bloom filter). 301 cuts load (browser caches); 302 enables analytics. 365B records in 10 yrs: 7 chars (62^7 ≈ 3.5 trillion) suffice.
- Crawler politeness? -> One back queue per host, one worker per queue with delay between fetches; front queues for priority; robots.txt, DNS cache, URL length cap against spider traps; content dedup by hash, URL dedup by bloom filter (400 pages/s).
- Fan-out on write vs read; celebrities? -> Write: precomputed feed, fast reads, huge cost for celebrities/inactive users. Read: compute on read, slower. Hybrid: push for normal users, pull for celebrities and merge. Feed cache stores only <post_id, user_id>.
- Autocomplete top 5 fast? -> Trie with top-k stored per node (~O(1) lookup), rebuilt weekly from aggregated logs, sharded by first letters via shard map. Cut ~24,000 QPS: browser cache 1 h (`cache-control: private, max-age=3600`), AJAX, log 1 in N queries.
- Geohash vs quadtree? -> Geohash: simple, easy index updates, fixed cell size. Quadtree: adapts to density, k-nearest, but in-memory (~1.71 GB for 200M businesses), rebuild takes minutes. Both query 8 neighbor cells (boundary issue).
- Cut YouTube CDN cost? -> Long-tail: only popular videos on CDN, rest from storage servers; fewer encodes for unpopular videos, encode short videos on demand; region-local videos not global; at huge scale own CDN at ISPs (Netflix).
- Maps ETA and rerouting? -> Location updates -> Kafka -> traffic DB and routing tiles. Shortest path = A* variants on routing tiles (cacheable). ETA via ML on live + historical traffic. Find affected users by storing per-user tile and parent tiles, not scanning routes.
- Email search: Elasticsearch or custom? -> Writes outnumber reads (index on every send/receive/delete). ES: easy, shard by user_id, async via Kafka, but two data copies. At Gmail scale build on LSM inside the store (disk I/O bottleneck). Small scale ES, huge scale integrated.
- Leaderboard: why Redis sorted set? -> SQL sorts the whole table (tens of seconds for millions). Sorted set (skip list + hash): ZINCRBY, ZREVRANGE, ZREVRANK O(log n); 25M users = 650 MB. At 500M DAU ≈ 65 GB, 250,000 QPS: shard by score range so top 10 lives on one shard.
- Payment reconciliation? -> Nightly PSP/bank settlement file (balances + all txns) vs ledger; ledger vs wallet. Mismatches: auto-fixable, manual queue, unclassifiable investigation queue. Last line of defense since retries/idempotency don't catch everything.
- Why no microservices/Kafka on exchange critical path? -> ~500 µs per hop, tens of ms for disk; need microseconds. One server, mmap, single thread pinned to CPU, event sourcing with sequencer, hot/warm engines, Raft leader election. Kafka fine for reporting.

## Architect-level
- Estimate and cut infra cost? -> Split compute / storage / egress; for content systems egress+CDN dominate. Levers: cold tiering, compression, erasure coding, fewer encodes, caching, reserved/spot for batch. Every saving costs latency or complexity.
- RPO/RTO and DR for payments? -> RPO = max data loss in time; RTO = max time to restore. Payments want RPO ≈ 0: sync replication to another AZ or Raft quorum across 3 AZs; DR region async for RTO minutes to tens of minutes. Drill failovers regularly.
- Active-active multi-region? -> Worth it for global latency or SLA beyond one region. Hard part: conflicting writes. Home region per user, or CRDT/last-write-wins for tolerant data. Money/inventory rarely active-active on one record. Nearly 2x cost.
- Monolith to microservices without downtime? -> Strangler fig: gateway in front, extract features one by one, shift traffic by percentage. Data is the hard part: CDC to new DB, shadow reads, then move writes; always a rollback path; split only for clear reasons (teams, load, deploy frequency).
- Secure a payment system? -> No card numbers (hosted page/tokenization, small PCI DSS scope); TLS in transit, encryption at rest with KMS; mTLS between services, least privilege, immutable audit log; rate limit, fraud detection, idempotency; verify PSP webhook signatures.
- AuthN/AuthZ across services? -> Central IdP (OAuth2/OIDC), gateway validates token, services get short-lived JWT (minutes, refresh tokens since JWT can't be instantly revoked). Fine-grained authorization lives near the data in the owning service, not only at gateway.
- SLO and error budget? -> SLO = user-visible measurable goal (e.g. 99.9% of payments succeed in 300 ms over 30 days). Error budget = remainder (0.1% ≈ 43.8 min/month): budget left -> ship faster; exhausted -> stability first. Alert on burn rate, not CPU. Five nines rarely worth it.
- Build or buy? -> Default managed for non-differentiating parts (queue, DB, search, auth); ch.26 suggests serverless early. Build when managed cost exceeds an ops team or needs are special (exchange microseconds, Netflix CDN). Count hidden costs: ops, on-call, upgrades, hiring.
- Service boundaries: technical or organizational? -> Conway's law: align with team and business boundaries (bounded contexts) so teams deploy independently. Too small = cross-team coordination for every change; too big = teams collide.
- Change schema of a huge live table? -> Expand and contract: add backward-compatible column, dual-write, backfill in rate-limited batches, switch reads, drop old column last; online schema tools (gh-ost, pg_repack); message schemas compatible both ways.
