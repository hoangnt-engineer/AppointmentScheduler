# Building Blocks (Lookup Cards)

Each card: use when / avoid when / rough numbers / main failure modes / alternatives. Numbers are order-of-magnitude on commodity hardware: use them for estimation, not SLAs. Numbers tagged (ch.N) come from the chapter itself.

## Load balancer L4 / L7
- Use: spread load over stateless servers, health checks, failover. L4 (TCP/UDP): long connections, WebSocket, non-HTTP. L7 (HTTP): route by path/header/cookie, TLS termination.
- Avoid: client-side LB already available (gRPC); L7 when minimum latency needed and no need to inspect content.
- Numbers: L4 adds <1 ms, holds millions of connections. L7 adds ~1 ms, tens to hundreds of thousands RPS/instance.
- Fails: LB itself is SPOF if single; bad health check evicts healthy servers; short idle timeout kills WebSockets.
- Alternatives: DNS round robin, GeoDNS, anycast, client-side LB, service mesh.

## API gateway
- Use: single entry for auth, rate limit, routing, protocol translation, logging (ch.05 puts rate limiter here).
- Avoid: heavy service-to-service internal traffic; piling business logic in it (second monolith).
- Numbers: +1-10 ms/request; tens of thousands RPS/instance.
- Fails: gateway down = system down; one bad route config hits all clients; default timeouts mismatch backends.
- Alternatives: L7 LB + service middleware, service mesh, BFF.

## CDN
- Use: static/rarely changing, read-heavy, distributed users: images, JS, video, map tiles.
- Avoid: per-request personalized data; long-tail rarely viewed content (ch.15 puts only popular video on CDN for cost).
- Numbers: edge hit 10-50 ms; static hit ratio usually >90%; ~0.02 USD/GB at scale (ch.15).
- Fails: stale content (slow invalidation); mass misses hit origin; cost overrun.
- Alternatives: object storage direct, own CDN (servers at ISP), P2P for video.

## Cache (Redis)
- Use: read-heavy, rarely changing, tolerates staleness. Special structures: sorted set leaderboard (26), pub/sub (18), counters for rate limiter (05).
- Avoid: sole source of truth for data that must not be lost (money); datasets many times larger than RAM with uniform access.
- Numbers: ~100,000 ops/s/node (more with pipelining); <1 ms in-DC; tens to hundreds GB/node.
- Fails: hot key on one node; stampede on expiry; failover loses unreplicated writes; eviction removes important keys.
- Alternatives: Memcached, in-process cache (Caffeine), DynamoDB DAX, CDN.

## Relational DB (PostgreSQL, MySQL)
- Use: transactions, constraints, relations, strong consistency: hotel booking (23), payment (27), Drive metadata (16).
- Avoid: continuous huge writes (metrics, logs), constantly changing schema, data beyond one node with no clear shard key.
- Numbers: few thousand to >10,000 QPS simple indexed queries per node; transactional writes ~1,000 TPS/node (ch.28 assumption); comfortable to few TB.
- Fails: replication lag (stale reads); connection exhaustion; lock contention/deadlock; table-locking migrations.
- Alternatives: NewSQL (CockroachDB, Spanner), manual sharding (Vitess, Citus), wide-column for write-heavy.

## Wide-column (Cassandra, HBase)
- Use: very high writes, query by partition key + clustering order: chat messages (13), email metadata (24), raw clicks (22), location history (18).
- Avoid: joins, multi-row transactions, ad hoc multi-field queries.
- Numbers: thousands to tens of thousands writes/s/node, p99 few ms; keep partitions under ~100 MB; blobs >1 MB impractical (ch.24).
- Fails: oversized/hot partitions; many tombstones slow reads; low-consistency reads see stale data.
- Alternatives: DynamoDB, Bigtable, ScyllaDB, HBase.

## Document DB (MongoDB, DynamoDB documents)
- Use: tree-shaped data, flexible schema, read/write whole document by id (ch.14 stores trie snapshots in MongoDB).
- Avoid: many cross-relations; frequent multi-document transactions; unbounded document growth.
- Numbers: thousands to tens of thousands ops/s/node; MongoDB 16 MB/document limit.
- Fails: ever-growing documents; schema drift across app versions; missing index = full collection scan.
- Alternatives: PostgreSQL JSONB, wide-column, KV store.

## Object storage (S3)
- Use: large immutable blobs: video, images, files, backups, map/routing tiles (19). Ch.25 designs it.
- Avoid: partial file edits; <10 ms latency; many tiny objects written continuously.
- Numbers: 11 nines durability; first byte tens of ms; ~3,500 PUT / 5,500 GET per second per prefix; objects up to 5 TB.
- Fails: per-request cost with small objects; abandoned multipart uploads cost money; wrong policy exposes data.
- Alternatives: HDFS, block storage (EBS), file storage (NFS/EFS), MinIO, Ceph.

## Message queue / log (Kafka)
- Use: decouple producer/consumer, absorb spikes, many consumers re-reading, order per key. Ch.20 designs it.
- Avoid: microsecond latency (29); synchronous request/response; complex per-message routing (RabbitMQ better).
- Numbers: partition tens of MB/s; broker hundreds of MB/s; end-to-end few to tens of ms; retention days to weeks (ch.20: 2 weeks).
- Fails: unbounded consumer lag; constant rebalance; hot partition from skewed key; shrinking ISR slows writes or loses durability.
- Alternatives: Pulsar, RabbitMQ, SQS/SNS, Kinesis, Redis Streams.

## Stream processor (Flink)
- Use: continuous windowed aggregation, stream joins, large state, internal exactly-once: ad clicks (22), metrics (21).
- Avoid: independent per-message transforms (plain consumer enough); daily batch (batch cheaper).
- Numbers: tens to hundreds of thousands events/s/core for simple ops; checkpoint every few seconds to minutes.
- Fails: state bloat; failing checkpoints; backpressure propagating to source; late events dropped.
- Alternatives: Kafka Streams, Spark Structured Streaming, Beam/Dataflow, hand-written consumer.

## Search (Elasticsearch)
- Use: full-text, multi-field filter, relevance ranking (ch.24 weighs it for email search).
- Avoid: source of truth; read-your-writes consistency; single-key lookups (plain DB cheaper).
- Numbers: new data searchable after ~1 s (refresh); 10-50 GB per shard; queries tens of ms.
- Fails: mapping explosion; reindex takes hours; index drifts from source DB.
- Alternatives: OpenSearch, Solr, PostgreSQL full-text, custom LSM-based index (ch.24).

## Time-series DB (InfluxDB, Prometheus)
- Use: steady heavy writes, reads by time range and label: metrics (21).
- Avoid: very high label cardinality (user_id, request_id); detailed event search (use a log store).
- Numbers: InfluxDB 8 core/32 GB >250,000 writes/s (ch.21); delta-of-delta compression: a 10 s interval costs ~4 bits instead of 32.
- Fails: cardinality explosion exhausts RAM; long-range queries on raw data very slow.
- Alternatives: TimescaleDB, M3, VictoriaMetrics, Cassandra with time schema.

## Coordination (ZooKeeper, etcd)
- Use: small strongly consistent metadata, leader election, service discovery, distributed locks: MQ brokers (20), Snowflake worker ids.
- Avoid: business database; heavy writes; large values.
- Numbers: few thousand to ~10,000 writes/s; GBs or less; 3 or 5 nodes.
- Fails: lose quorum = no writes; session timeouts cause repeated leader changes; watch storms.
- Alternatives: Consul, embedded Raft (Kafka KRaft), DynamoDB conditional writes.

## Unique ID generator
- Use: unique, time-sortable IDs without coordination. Ch.08: Snowflake 64-bit.
- Avoid: gapless IDs required by law (invoice numbers); IDs that leak growth rate.
- Numbers: Snowflake 4,096 IDs/ms/machine, 69 years (ch.08); UUID 128-bit, unsorted (UUIDv7 sortable).
- Fails: clock moving backwards -> duplicates; duplicate worker id; ticket server SPOF.
- Alternatives: UUID/ULID/UUIDv7, ticket server (auto-increment), block-allocated ID ranges.

## Rate limiter
- Use: abuse protection, fairness, protect downstream (ch.05).
- Avoid: when the real problem is lack of capacity (hides design flaw).
- Numbers: Redis adds ~1 ms/request; sliding window counter error 0.003% (Cloudflare).
- Fails: read-then-write counter race; Redis down -> choose fail-open or fail-closed; multi-region counters unsynced.
- Alternatives: in-process limiter (approximate), gateway built-in, daily quota in business layer.

## WebSocket gateway
- Use: server push, bidirectional, low latency: chat (13), nearby friends (18), navigation (19).
- Avoid: rare updates (polling enough); one-way push only (SSE simpler).
- Numbers: ~10 KB RAM/connection (ch.13) -> 1M connections ≈ 10 GB; tuned server holds hundreds of thousands to ~1M connections.
- Fails: deploy/crash makes clients reconnect simultaneously; stateful so hard to scale and drain.
- Alternatives: long polling, SSE, APNs/FCM push when app closed.

## Upload via pre-signed URL
- Use: client uploads large file straight to object storage; API server only issues signed URL: YouTube (15), Drive (16), S3 (25).
- Avoid: need to inspect/transform content before storing; tiny files (plain API request simpler).
- Numbers: URL expires minutes to hours; S3 multipart parts >= 5 MB, max 10,000 parts; ch.25: 1.6 GB file as 8 parts of 200 MB.
- Fails: leaked URL; abandoned uploads not cleaned; client sends wrong type/size, so validate on the "upload done" event.
- Alternatives: upload via API server, resumable protocol (tus), CDN edge upload.

## Frequent choices (A vs B)
| Choice | Pick A when | Pick B when |
|---|---|---|
| SQL / NoSQL | Transactions, relations, strong consistency (hotel, payment) | Heavy writes, simple schema, scale-out (chat, location history, metrics) |
| Push / pull | Low latency, few receivers (fan-out on write) | Receivers pace themselves, many receivers (consumers pull from queue) |
| Polling / long polling / WebSocket | Simple, rare updates | Bidirectional real-time (chat, nearby friends) |
| Pessimistic / optimistic lock | High contention | Low contention (hotel booking ~3 TPS) |
| Replication / erasure coding | Low latency | Save space (50% overhead vs 200%) |
| 301 / 302 | Reduce load | Need analytics |
| Stream / batch | Near real-time | Recompute, reconcile, huge volume |
| Lambda / Kappa | Separate exact batch + fast stream paths | Single code path, recompute by replaying stream (ch.22) |
| Hash+collision / base62 | Hard-to-guess fixed length codes | No collisions, ID generator available (ch.09) |
| UUID / Snowflake | No coordination, no ordering needed | 64-bit, time-sortable |
| Fan-out on write / read | Normal users, read > write | Celebrities, inactive users |
| Geohash / quadtree | Simple, easy index updates | Uneven density, need k-nearest |
| Metrics pull / push | Known targets, easy debug (Prometheus) | Short jobs, behind NAT/firewall, dynamic targets |
| Cache-aside / write-through | Read-heavy, slight staleness OK, cache may be lost | Cache must match DB, slower writes OK |
| Hash / range sharding | Key queries, even spread | Range queries, accept rebalancing |
| Local / global secondary index | Write-heavy, rare index reads | Index reads dominant, accept index lag |
| Sync / async replication | No lost writes (money), accept latency | Low latency, accept losing seconds on failover |
| 2PC / Saga or TC/C | Single DB or few parties, true atomicity | Many services/orgs, accept intermediate states |
| Saga choreography / orchestration | Few steps/services | Many steps, need central visibility (ch.28 chose orchestration) |
| Kafka / RabbitMQ | High throughput, replay, long retention, per-partition order | Flexible routing, per-message ack, work queues |
| Redis sorted set / DynamoDB | Exact rank, real-time, fits RAM | Managed, top-10 by scatter-gather, percentile rank acceptable (ch.26) |
| Managed / self-built | Small team, fast launch (serverless ch.26) | Huge scale where cost/latency is a competitive edge (CDN ch.15, exchange ch.29) |
| Microservices / single box | Many teams, independent deploys | Microsecond latency, determinism (ch.29) |
| L4 / L7 LB | Long-lived, non-HTTP, speed | Path/header routing, TLS termination |
| REST / gRPC | Public API, varied clients, easy debugging | Internal, strict schema, streaming, small payloads |
