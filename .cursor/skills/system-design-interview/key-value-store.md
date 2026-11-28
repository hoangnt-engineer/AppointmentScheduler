# Key-Value Store (Dynamo / Cassandra style)

**Problem & scope**: Distributed KV store with only `put(key, value)` and `get(key)`; value is opaque. Small pairs (< 10 KB), big total data, high availability, automatic scaling, tunable consistency, low latency.
Single server = in-memory hash table (+ compression, hot data in RAM) runs out of room quickly, hence the distributed design.

## Back-of-envelope
- Source gives only the size bound (< 10 KB per pair) and Merkle sizing: 1M buckets for 1B keys = 1,000 keys per bucket.
- Supplementary (assumptions, not book): 100M DAU, 10 writes + 50 reads/user/day, 1 KB values, N=3, W=R=2 -> ~11.6K write QPS avg (~35K peak), ~57.9K read QPS avg (~174K peak), ~453K storage ops/s at peak, 100 GB/day new logical data, 36.5 TB/year logical (x3 replicas = 109.5 TB). Keep disks <= 50% full for LSM compaction; capacity (not QPS) sets node count.

## High-level design
- Peers, no single point of failure; any node can act as coordinator (proxy between client and nodes). Each node has: client API, failure detection, conflict resolution, failure repair, replication, storage engine.
- Partition: consistent hashing ring; key stored on first server clockwise.
- Replicate asynchronously to N servers (first N distinct physical servers clockwise), in different data centers.
- Tunable consistency by quorum (N, W, R); conflicts detected with vector clocks.
- Write path (Cassandra style): 1) commit log on disk, 2) memtable (memory cache), 3) when full flush to SSTable (sorted `<key, value>` list) on disk.
- Read path: 1) memory, return if found; 2) else bloom filter to find candidate SSTables; 3) read them; 4) return.

| Goal / problem | Technique |
|---|---|
| Big data, partitioning, incremental scaling, heterogeneous servers | Consistent hashing |
| High read availability | Replication, multiple DCs |
| High write availability | Versioning + vector clocks |
| Tunable consistency | Quorum |
| Temporary failure | Sloppy quorum, hinted handoff |
| Permanent failure | Merkle tree (anti-entropy) |
| Data center outage | Cross-DC replication |

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| CAP stance | CP vs AP (CA doesn't exist: partitions unavoidable) | AP with eventual consistency (Dynamo, Cassandra; book recommends). CP (reject writes) when wrong data is worse, e.g. banks. |
| Quorum config | `W+R>N`, R=1/W=N, W=1/R=N, `W+R<=N` | `W+R>N` = strong (read/write sets overlap), common N=3, W=R=2. R=1,W=N fast reads; W=1,R=N fast writes; `W+R<=N` no strong guarantee. |
| Consistency model | Strong, weak, eventual | Eventual: replicas converge given time; concurrent writes need client reconciliation via versioning. |
| Conflict handling | Vector clocks vs last-write-wins (supplementary) | Vector clocks never lose writes but client reconciles and list can grow (truncate oldest pairs); LWW simple but loses writes under clock skew. |
| Failure detection | All-to-all multicast vs gossip | Gossip: heartbeat counters sent to random nodes; no increase for a period = down; need >= 2 independent sources. |
| Temporary failure | Strict quorum vs sloppy quorum | Sloppy quorum + hinted handoff: pick first W/R healthy servers on the ring, stand-in holds data and hands back on recovery. |
| Permanent failure | Full compare vs Merkle tree | Merkle tree: find differing buckets, sync only those. |
| Storage engine | LSM tree vs B-tree (supplementary) | LSM (write-heavy, data larger than RAM; needs bloom filter on reads). |

## Deep dive
- W=1 does NOT mean write to one server: coordinator still sends to all N, only waits for 1 ack.
- Vector clock = list of `[server, version]`. Write via Si: increment `[Si, vi]` or add `[Si, 1]`.
  - D1([Sx,1]) -> D2([Sx,2]) -> via Sy: D3([Sx,2],[Sy,1]); concurrently via Sz: D4([Sx,2],[Sz,1]) -> conflict -> client reconciles, writes via Sx: D5([Sx,3],[Sy,1],[Sz,1]).
  - X is ancestor of Y (no conflict) if every counter in Y >= X. Siblings (conflict) if each has a counter smaller than the other.
- Gossip example: member table with heartbeat counter + timestamp; stale counter confirmed by other nodes -> mark dead and spread.
- Merkle tree: split key space into buckets (e.g. keys 1-12 into 4), hash each key, one hash per bucket, build up to root (parent = hash of children). Compare roots (5357 vs 9213 differ), descend into differing child, sync only the differing bucket.
- Tombstones (supplementary): deletes write a tombstone kept >= `gc_grace` (e.g. 10 days) so a dead replica doesn't resurrect old data on return; repair must finish within that window.
- Read repair (supplementary): coordinator compares replica versions, writes newest to stale replica.
- Physical layout (supplementary): commit log (append-only), memtable, SSTable Data/Index/Summary/Filter files, hints directory. Bloom filter ~10 bits/key for 1% false positives.

## Pitfalls & bottlenecks
- Sloppy quorum breaks `W+R>N` overlap when stand-in node is outside the original N.
- Hot partition: add random key suffix and merge on read, cache hot keys. Oversized partitions: split by time.
- Compaction not keeping up -> more SSTables per read, disk fills; keep disk < 50%.
- Too many tombstones -> read timeouts; avoid queue-like write/delete patterns, prefer TTL.
- One slow replica inflates p99: speculative retry to a third replica after p95.
- All replicas in one AZ/machine; replication is not backup (accidental delete replicates).
- Sizing by QPS only, forgetting replication factor and compaction headroom.

## Interview talking points
- Pick CP vs AP with a reason; explain `W+R>N` and why W=1 still sends to all replicas.
- Vector clock walkthrough and how conflicts are detected; its downsides.
- Temporary vs permanent failure, each with its own mechanism (hinted handoff vs Merkle tree).
- LSM write path (commit log -> memtable -> SSTable) and read path (memtable -> bloom filter -> SSTables).
- Follow-ups: how to delete in an eventually consistent system; vector clock vs LWW; multi-region (LOCAL_QUORUM, async cross-region); when to buy DynamoDB; migration from a single Postgres (dual-write, backfill, shadow read).
