# Partitioning (Chapter 6)

When data size or throughput exceeds one machine, split records into partitions (each record belongs to exactly one partition) to distribute load evenly. Terminology varies: **shard** (`MongoDB`, `Elasticsearch`), **region** (`HBase`), **tablet** (`Bigtable`), **vnode** (`Cassandra`, `Riak`), **vBucket** (`Couchbase`). Partitioning normally pairs with replication: each partition has a leader on one node and followers on others.

## Concept

### Key-Range vs. Hash Partitioning

- **Skew & hot spots**: Uneven partition load is *skew*; an overloaded partition is a *hot spot* (worst case: 1 of 10 nodes does all work). Random placement spreads evenly but breaks lookup location.
- **Key-range partitioning**: Contiguous sorted key intervals (`Bigtable`, `HBase`, `RethinkDB`), boundaries adapted dynamically to data distribution. Enables cheap range scans; vulnerable to pattern hot spots (e.g., pure timestamp keys route all writes for "today" to one partition—fix by prefixing `sensor_id` before timestamp, sacrificing cross-sensor time-range single queries).
- **Hash partitioning**: Strong deterministic hash (`MD5` in `Cassandra`, `MongoDB`) assigns uniform ranges of hash values (`Cassandra`, `MongoDB`, `Riak`, `Voldemort`). Destroys sort order across keys (range queries scatter across all partitions).
- **Compound keys (`Cassandra`)**: Hash only the first column `(user_id)` to choose the partition, sort remaining columns `(update_timestamp)` within the partition—gives fast time-ordered queries for one entity on a single partition.

### Hot Keys Beyond Hashing

Even hash partitioning sends every operation for one popular key (e.g., celebrity with millions of followers) to a single partition. Most DBs do not mitigate this automatically. Application workaround: append a 2-digit random suffix (`00`–`99`) to split writes across `100` keys/partitions; reads fetch and merge all `100` sub-keys. Track salted keys explicitly and apply only to extreme hot keys.

### Secondary Indexes

Secondary indexes look up by non-key values (e.g., `color = red`), which do not align with primary-key partitions:

| Dimension | Local Index (Document-Partitioned) | Global Index (Term-Partitioned) |
|---|---|---|
| Storage | Each partition indexes only its own documents | Single global index, itself partitioned by indexed term (`a–r` on P0, `s–z` on P1) |
| Writes | Touches only the document's single partition | May touch multiple index partitions |
| Reads | **Scatter/gather** across every partition; suffers tail latency amplification | Routes directly to the partition holding the term |
| Freshness | Synchronous with local partition write | Typically updated **asynchronously** (DynamoDB GSI: fractions of a second normally, longer during faults) |
| Products | `MongoDB`, `Cassandra`, `Elasticsearch`, `SolrCloud` | `DynamoDB` GSI, `Riak` search |

### Rebalancing

Goals: even load post-rebalance, uninterrupted reads/writes during movement, minimal data transfer.

- **Never use `hash mod N`**: With `hash = 123456`, `mod 10 = node 6`, `mod 11 = node 3`, `mod 12 = node 0`—changing node count moves nearly every key.

| Strategy | Mechanism | Products | Drawbacks |
|---|---|---|---|
| **Fixed number of partitions** | Create far more partitions than nodes (e.g., `1,000` for `10` nodes). New nodes steal entire partitions (`50` from each of `4` nodes). Key-to-partition never changes. | `Riak`, `Elasticsearch`, `Couchbase`, `Voldemort` | Initial partition count caps max nodes; partition size grows indefinitely with data |
| **Dynamic partitioning** | Split partition in half above size threshold (`HBase` default `10 GB`), merge below threshold (like B-tree nodes). | `HBase`, `RethinkDB`, `MongoDB` | Empty DB starts with 1 partition (single-node bottleneck); mitigate with pre-splitting |
| **Proportional to nodes** | Fixed partitions per node (`Cassandra` default `256` vnodes/node). New node randomly splits existing partitions and claims half. | `Cassandra`, `Ketama` | Requires hash partitioning |

### Request Routing

Three models: (1) any node forwards to target node, (2) dedicated routing tier, (3) partition-aware client. Coordination approaches:
- **Centralized metadata service**: `ZooKeeper` stores authoritative partition-to-node mapping and notifies routing tiers on changes (`HBase`, `SolrCloud`, `Kafka` in 2017, `Espresso`/`Helix`); `MongoDB` uses config servers + `mongos`.
- **Gossip protocol**: Nodes disseminate cluster state peer-to-peer with no external coordinator (`Cassandra`, `Riak`).

## Trade-offs

| Dimension | Key-Range Partitioning | Hash Partitioning |
|---|---|---|
| Range queries | Cheap; keys remain sorted | Lost; adjacent keys scatter everywhere (`MongoDB` hashed mode queries all shards) |
| Load distribution | Risks access-pattern hot spots | Uniform across keys, except identical hot keys |

## When to Use

| Primary Access Pattern | Recommended Partition Key | Avoid |
|---|---|---|
| Fetch all data for one user | `user_id` | Time-based keys |
| Time-series across many devices | `(device_id, time)` (hash `device_id`, sort `time`) | Timestamp-only keys (creates single hot partition) |
| Ordered event stream per order | `order_id` | Random keys (destroys per-order ordering) |
| Few massive enterprise tenants | `account_id` + random suffix for hot accounts only | Salting every key (hurts normal read fan-out) |
| Prefix / alphabetical range queries | Key-range partitioning | Hash partitioning (loses range scans) |

### Product Mapping (Source Notes)

| Product | Partitioning Mechanism | Practical Notes |
|---|---|---|
| `DynamoDB` | Hashed partition key + range sort key | Per-partition throughput caps; GSIs are asynchronously updated |
| `Cassandra` | Hash on first PK column; vnodes (`256`/node in older defaults) | Oversized partitions (hundreds of MB) degrade performance |
| `MongoDB` | Range or hash shard key, auto-splitting chunks | Monotonically increasing shard keys cause hot shards |
| `Kafka` | `hash(message key) % partition_count` | Increasing partitions later remaps keys and breaks per-key ordering |
| `Elasticsearch` | Fixed primary shard count set at index creation | Changing shard count requires full reindex; local index uses scatter/gather |
| `Redis Cluster` | `16,384` hash slots across nodes | Multi-key ops require same slot (use hash tags `{user1}`) |
| `PostgreSQL` | Declarative table partitioning (single node) or `Citus` (distributed) | Time-based partitions let you drop old data instantly |

## Pitfalls

- **Unstable built-in hash functions**: Never partition with language defaults like Java `Object.hashCode()`—outputs can differ across JVM processes.
- **"Consistent hashing" confusion**: Originally coined for CDN caches, rarely used by databases, and unrelated to data consistency; prefer the term *hash partitioning*.
- **Auto failure detection + auto-rebalancing cascade**: Overloaded slow node -> peers declare it dead -> trigger rebalancing -> data migration overloads remaining nodes and network -> cascading collapse. Require human approval before rebalancing.
- **Kafka/Elasticsearch sizing too late**: Because changing `Kafka` partition counts breaks key ordering and changing `Elasticsearch` primary shards requires reindexing, estimate growth upfront.
- **Checklist**: Verify high key cardinality and even distribution; keep hot queries single-partition; monitor per-partition load for hot keys; require manual sign-off for rebalancing.
