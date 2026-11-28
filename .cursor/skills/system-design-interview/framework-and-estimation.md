# Framework and Estimation

## 4-step framework (45-60 minute interview)

| Step | Time (45 min) | What to do | Interviewer evaluates |
|---|---|---|---|
| 1. Understand the problem, set scope | 3-10 min | Ask about core features, users (DAU), read/write ratio, latency, data scale, constraints. Write functional + non-functional requirements. Estimate QPS and storage. | Asks the right questions; does not jump into design |
| 2. High-level design, get buy-in | 10-15 min | Draw main blocks (client, LB, service, cache, DB, queue). Define APIs. Data model. Walk 1-2 main flows. Ask interviewer if they agree. | End-to-end working design, two-way communication |
| 3. Deep dive | 10-25 min | Pick 2-3 hardest components (often hinted by interviewer): algorithm, bottleneck, sharding, consistency, failures. | Technical depth, trade-offs stated |
| 4. Wrap up | 3-5 min | Summarize, point out remaining bottlenecks, error handling, monitoring, what changes at 10x scale. | Critical view of own system |

**Do**: ask when unclear; think out loud; offer several options then pick one with a reason; prioritize the most important part first; write numbers on the board.
**Don't**: design before requirements are fixed; go deep on one component too early; think silently for long; assume a single right answer; skip failures and monitoring.

Note: the source marks this framework (and the two sections below) as supplementary general knowledge, not from the case-study chapters.

## From one server to millions of users

Typical stack: User -> DNS -> CDN (images, JS, video) / Load balancer -> stateless web servers -> Cache (Redis) / DB master (writes) -> replicas (reads) / Message queue -> workers / shared session store.

| Block | Problem it solves | Interview talking point |
|---|---|---|
| Separate web and DB | Scale independently | SQL for relations and transactions. NoSQL for very low latency, unstructured data, huge volume. |
| Scale up / scale out | One machine has limits and is a single point of failure | Scale out needs stateless web servers: move session to Redis or DB. |
| Load balancer | Spread load, failover | Round robin, least connections, hash by IP. Health checks. L4 vs L7 LB. |
| DB replication | Read-heavy load, high availability | Master takes writes, replicas serve reads. Replica lag, so "read right after write" must read master. |
| Cache | Reduce DB load and latency | Cache-aside, TTL, eviction (LRU, LFU), SPOF, thundering herd. Cache only read-heavy, rarely changing data. |
| CDN | Static content near users | TTL, cost, invalidation via version in URL, fallback to origin. |
| Message queue | Decouple producer/consumer, absorb spikes | Async, retry, at-least-once so consumers must be idempotent. |
| Sharding | Data and writes exceed one machine | Choose shard key, resharding (consistent hashing), hotspots (celebrity), cross-shard joins. |
| Multi data center | Global latency, regional failure | GeoDNS, data sync between DCs, deploy and test in every DC. |
| Logging, metrics, automation | Operate at scale | See metrics and alerting chapter. |

### CAP and consistency levels

- On a network partition choose Consistency (all nodes return latest data) or Availability (every request answered). Partitions are unavoidable, so the real choice is CP (banking: reject writes when unsure) or AP (news feed: slightly stale beats an error).
- A KV store chooses between the two via quorum (see `key-value-store.md`).

| Level | Meaning | Where used |
|---|---|---|
| Strong | Read always sees latest write | Wallet, payment, hotel reservation |
| Eventual | Replicas converge after some time | Dynamo-style KV store, news feed |
| Read-your-writes | Writer immediately sees own change | Chat, comments |

## Back-of-envelope estimation

### Powers of 2

| Power | Approx | Name |
|---|---|---|
| 2^10 | 1 thousand | 1 KB |
| 2^20 | 1 million | 1 MB |
| 2^30 | 1 billion | 1 GB |
| 2^40 | 1 trillion | 1 TB |
| 2^50 | 1 quadrillion | 1 PB |

### Availability

| SLA | Downtime / year |
|---|---|
| 99% | 3.65 days |
| 99.9% | 8.77 hours |
| 99.99% | 52.6 minutes |
| 99.999% | 5.26 minutes |

### Latency numbers (orders of magnitude)

| Operation | Time |
|---|---|
| L1 cache reference | ~1 ns |
| Mutex lock/unlock | ~100 ns |
| RAM reference | ~100 ns |
| Compress 1 KB (Zippy) | ~10 us |
| Send 2 KB over 1 Gbps network | ~20 us |
| Read 1 MB sequentially from RAM | ~250 us |
| Round trip within same data center | ~500 us |
| Disk seek | ~10 ms |
| Read 1 MB sequentially from network | ~10 ms |
| Read 1 MB sequentially from disk | ~30 ms |
| Packet California -> Netherlands -> California | ~150 ms |

Takeaways: RAM is fast, disk is slow; avoid disk seeks; compress before sending over the network; cross-DC calls are expensive.

### Worked pattern: QPS and storage (Twitter-like)

- 300M MAU, 50% daily active -> 150M DAU.
- 2 tweets/user/day -> write QPS = 150M x 2 / 86,400 s ~ 3,500.
- Peak QPS ~ 2 x QPS ~ 7,000.
- 10% of tweets carry 1 MB media -> 150M x 2 x 10% x 1 MB = 30 TB/day; 5 years ~ 55 PB.

Tips: round aggressively (86,400 ~ 100,000), write down assumptions, write units. The interviewer grades the process, not the exact number.

Estimation recipe: DAU -> actions/user/day -> QPS (/ 86,400) -> peak (x2) -> bytes per record x records/day -> x 365 x years for storage.
