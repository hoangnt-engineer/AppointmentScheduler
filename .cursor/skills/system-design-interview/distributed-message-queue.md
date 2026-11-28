# Distributed Message Queue (Kafka-style)

## Problem & scope
- Producers publish text messages (KB-sized); consumers read them in write order, possibly many times (replay). Retention 2 weeks. Configurable at-least-once / at-most-once / exactly-once.
- Non-functional: configurable for high throughput (log aggregation) or low latency (traditional queue); scalable, durable (disk + replication), handles bursts.
- Traditional queue (RabbitMQ-style) is simpler: in-memory, delete after delivery, no ordering guarantee. This design adds streaming features (long retention, replay, ordering).

## Back-of-envelope
- The source gives no QPS; messages are KB-sized so I/O units are small, so batch everywhere.
- 2-week retention means large disk, so cheap high-capacity disk with sequential access. Sequential RAID throughput is a few hundred MB/s; random access is slow.
- Supplementary (assumptions, not from the book): 1M msg/s x 1 KB = 1 GB/s; 14 days x 3 replicas ~ 3.6 PB raw (~0.9 PB with 4x compression). Disk, not network, decides broker count.

## High-level design
- Producer -> push -> Broker (leader of partition) -> pull <- Consumer group.
- Broker: data storage (partitions as WAL segments) + state storage (consumer offsets).
- Metadata storage: topic config (partitions, retention, replica plan). Coordination service (ZooKeeper/etcd): service discovery + leader election (one active controller assigns partitions). ZooKeeper can hold metadata + state + coordination, leaving brokers with data storage only.
- Message fields: key (picks partition, `hash(key) % numPartitions`, may be absent), value, topic, partition, offset, timestamp, size, crc. Topic + partition + offset identifies a message.
- Topic split into partitions (FIFO queues) spread across brokers. Same key goes to same partition.
- Pub-sub = topics; point-to-point = all consumers in one consumer group.
- Rule: within a group, one partition is read by exactly one consumer. More consumers than partitions leaves idle consumers.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Message storage | Database vs write-ahead log (WAL) | WAL: append-only files, purely sequential, leans on OS disk cache. DB is a bottleneck for heavy read + write. |
| Batching | Large vs small batches | Large = high throughput, high latency. Small = low latency, slightly worse disk use. Tunable knob. |
| Producer routing | Separate routing layer vs embedded in client library | Embedded routing + in-memory buffer: fewer hops, producer picks partition, batches. Routing layer adds a hop and prevents batching. |
| Consumer model | Push vs pull | Pull: consumer controls rate, easy catch-up/scale, strong batching. Cost: wasted polls on empty queue (fix: long polling). |
| Replication ack | `ack=all` / `1` / `0` | all = slowest ISR, most durable (no loss). 1 = leader only, lost if leader dies pre-replication. 0 = no wait/no retry, for metrics/logging. |
| Replicas to wait on | All replicas vs ISR | ISR: a slow replica would otherwise stall the partition. Trade performance vs durability. |
| Delivery semantics | at-most / at-least / exactly once | At-least-once is the mandatory baseline; exactly-once costs performance and complexity, use for finance. |
| Message filtering | Topic per consumer type / consumer-side / broker-side | Broker-side by metadata tags, not payload (decode/decompress cost, sensitive data). Topic-per-type couples producers to consumers. |
| Offset/metadata store | Broker-local vs ZooKeeper | ZooKeeper KV: small, frequently updated, needs strong consistency (later Kafka moved offsets into brokers). |

## Deep dive
- **WAL segments**: partition = directory with `segment-1, segment-2...`. Only the active segment is appended; a new one starts at max size. Old inactive segments are read-only and pruned by retention/size.
- **Producer flow**: send -> cache replica plan from metadata -> leader; followers pull; leader commits when enough in-sync replicas have it; ACK.
- **Consumer group coordinator**: found by hashing group name (all members hit the same broker; distinct from the cluster coordination service). Assignment strategies: round-robin, range.
- **Rebalance** (triggered by join, leave, death, partition-count change): members heartbeat; coordinator replies "rejoin" on next heartbeat; picks a group leader; leader builds the partition plan and sends via SyncGroup; coordinator distributes it. Death = heartbeat timeout -> same flow. Messages: `JoinGroup`, `SyncGroup`, `Heartbeat`, `LeaveGroup`.
- **ISR example**: `replica.lag.max.messages = 4` -> follower lagging fewer than 4 messages stays in ISR; leader always in ISR. Offset is committed once every ISR has it (e.g. leader has 10-15, committed 13).
- **Replication**: 3 replicas of each partition on different brokers; producer writes only to leader; followers pull; controller builds replica distribution plan, stored in metadata storage.
- **Semantics map**: at-most-once = `ack=0` + commit offset before processing. At-least-once = `ack=1/all` + retry + commit after successful processing (duplicates possible; dedup by unique key). Exactly-once = complex.
- **Broker dies**: controller detects, builds new plan, new replica joins as follower to catch up; leader moves if needed.
- **Add broker**: temporarily add the new replica (4 replicas), drop the surplus once caught up, so no data loss. Removing is similar.
- **Partition count change**: increase = old messages stay put, new ones spread, consumers rebalance. Decrease = removed partition stops receiving but stays readable until retention expires; not a way to free space immediately.
- **Delayed/scheduled messages**: delayed messages go to temporary storage (special topics) in the broker; a timing function (fixed delay levels like RocketMQ 1s..2h, or hierarchical time wheel) moves them to the real topic when due.
- **Retry**: send failed messages to a retry topic so they don't block others. Historical data: archive truncated data to HDFS/object storage.

## Pitfalls & bottlenecks
- Parallel read of one partition breaks ordering; provision enough partitions up front.
- Slow replica with `ack=all` and no ISR stalls writes; min ISR too high = slower, too low = less safe.
- All replicas of a partition on one broker, or all replicas dead = data loss; cross-data-center replicas are safer but add latency.
- Rebalance with hundreds of consumers can take minutes.
- Tiny I/O: unbatched requests kill throughput.
- Supplementary (not from book): hot partition from a skewed key; poison message looping on one offset; consumer lag beyond page cache hits disk.

## Interview talking points
- WAL with segments because access is sequential; batching everywhere.
- Topic/partition/consumer group and one-consumer-per-partition to keep order.
- Justify pull over push; narrate rebalance (JoinGroup, SyncGroup).
- ISR, three ack levels, and link ack + offset-commit order to the three delivery semantics.
- Broker failure recovery and adding brokers without data loss.
- Know where a traditional queue would simplify the design. Expect: "why not two consumers per partition?", "acks=all but still lost data?" (min ISR = 1).
