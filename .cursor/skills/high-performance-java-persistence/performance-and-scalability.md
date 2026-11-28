# Performance and Scalability (Part I, ch. 1)

## Transaction time model
**Rule:** Every optimization cuts one of five components of transaction time `T = t_acq + t_req + t_exec + t_res + t_idle`, without sacrificing integrity.

| Component | Meaning | Cut with |
|---|---|---|
| `t_acq` | wait for a pooled connection | pool sizing (Little's Law), p99 metrics |
| `t_req` | sending statements over the network | JDBC batching, sequence + pooled optimizer, `order_inserts` |
| `t_exec` | DB parse / plan / execute | plan cache, indexes, suitable isolation, short locks |
| `t_res` | returning results | only needed rows/columns, DTO projection, pagination, fetch size |
| `t_idle` | app holds the connection but does other work (e.g. HTTP call mid-transaction) | short transactions, no Open Session in View, caching |

**Why:** Response time = performance (one transaction's duration). Throughput = scalability (transactions/time). A scalable system keeps response time low as load grows. Shorter transactions release connections sooner, so the same pool serves more requests.

## Universal Scalability Law (why more connections != more throughput)
`C(N) = N / (1 + α(N−1) + βN(N−1))`, `X(N) = X(1)·C(N)`
- `α` contention (serial work, e.g. two transactions on the same row waiting for a lock) flattens the curve.
- `β` coherency (cost of sessions seeing each other's changes: buffers, latches) grows with N² and makes throughput **drop** past a peak.
- `β = 0` degenerates to Amdahl's law. Optimal connections: `N_max = √((1−α)/β)`.
- Source example `α=0.1, β=0.0001`: N=10 → 5.24x, N=50 → 8.14x, N=95 → 8.41x (peak), N=200 → 8.04x. Going 50→95 gains ~3% for ~2x DB resources.

**Pitfall:** A bigger pool is not faster. Long transactions hold locks longer and raise `α`; shortening transactions lifts the whole curve.

## DB-side connection limits
- Each connection = TCP socket + server resources. SQL Server/MySQL: one thread per connection; PostgreSQL: one OS process per connection (why it needs a pool badly); Oracle: thread on Windows, process on Linux.
- DB is bounded by CPU, RAM (buffer pool), disk I/O (cache misses, redo/WAL flush at commit), and locks (even MVCC needs exclusive write locks). When one saturates, more load only adds contention.
- First step is always: optimize the real data-access pattern. Capacity planning is a measure → monitor loop.

## Scale up vs scale out
- Scale up = bigger machine; scale out = more machines (harder, distributed complexity). Consider hardware, licensing, dev and ops cost. A single server is a single point of failure → replication is nearly mandatory.
- **Master–Slave:** master takes all writes, slaves serve reads (good when reads > writes). Replication binary (WAL/redo) or statement-based. Usually async → slaves lag (eventual consistency); promoting a lagging slave trades consistency/durability for latency (warm standby). A synchronous slave = hot standby, but higher response time. Moving read-only transactions to slaves also speeds up read-write ones on the master.
- **Multi-Master:** all nodes accept writes, conflicts possible. Avoid conflicts with 2PC (always in sync, slower writes, rollback everywhere if a node is unreachable) or allow conflicts with async replication + conflict detection/merge (better throughput, may need human resolution).
- **Sharding:** split data across nodes when it exceeds one replication cluster (different from partitioning inside one server). Each shard self-contained; a transaction should touch one shard; cross-shard joins usually forbidden. Benefit: smaller per-node data, indexes fit in memory. Small reference tables (e.g. `country`) replicated to all shards; user + related data live in one shard. MySQL Cluster (NDB) auto-shards by PK hash and allows cross-shard joins but loses InnoDB features (MVCC, many isolation levels).
- **Author's recommendation: sharding is the last resort.** Order: optimize data access → increase single-node capacity → add replicas until replication lag is unacceptable → then shard.

## Scaling decision order (added by summarizer, not in the original book)
1. Data access optimization (indexes, no N+1, batching, fewer rows/columns) — always first.
2. Cache (2LC, Redis) — read-heavy, rarely changed data.
3. Scale up. 4. Read replicas + read routing. 5. Table partitioning. 6. Sharding.

## Read routing to a replica
- In Spring: `AbstractRoutingDataSource` choosing by `TransactionSynchronizationManager.isCurrentTransactionReadOnly()`, wrapped in `LazyConnectionDataSourceProxy` so the connection is acquired only after the transaction knows it is read-only.
- Pitfalls: read-your-writes (read from primary for a few seconds after a write); read-then-write decisions (stock check then decrement) must read from the primary.

## Multi-tenant models
| Model | Pros | Cons |
|---|---|---|
| shared tables + `tenant_id` | cheapest, one schema | data leak if tenant condition forgotten; use Hibernate `@Filter` or PostgreSQL Row Level Security |
| schema per tenant | better isolation | migration runs N times |
| database per tenant | max isolation | expensive, one pool per DB |

## Capacity planning and metrics
- Measure peak TPS, p50/p95/p99, read/write split; estimate 12–24 month growth and burst factor (e.g. ×3); find the saturating resource first (CPU, I/O, connections, lock waits); load test with increasing threads and plot throughput vs N to find the USL break point.
- Monitor: p50/p95/p99 per endpoint and query, TPS, error rate, DB CPU, buffer hit ratio, connections in use, lock waits, replication lag. Alerts: p99 over SLO for 5 min, replication lag above tolerance, DB CPU >70% sustained.
