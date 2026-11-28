# Stream Processing (Chapter 11)

Real-world data is unbounded and continuous. Stream processing reduces latency from hours/days (batch) to sub-seconds by processing immutable events as they occur.

## Concept

### Event Streams, Brokers & Partitioned Logs

An **event** is a small, immutable timestamped record of a past occurrence. Polling a DB grows prohibitively expensive as poll frequency rises, so consumers subscribe via messaging. Every messaging system answers two questions:
1. **Backpressure (producer > consumer)**: Drop messages, buffer in a queue (and decide whether overflow crashes or spills to disk), or block producer (`TCP`, Unix pipes).
2. **Durability on node crash**: Requires disk writes and replication (acceptable to lose occasional sensor readings; unacceptable for billing/event counters).

- **Traditional Brokers (`JMS`, `AMQP`)**: Delete messages after consumer `ack`; assume short queues; support per-message parallel load balancing and fan-out. **Reordering hazard**: if Consumer 2 crashes before acking `m3` while Consumer 1 processes `m4`, redelivery hands `m3` to Consumer 1 -> order becomes `m4, m3, m5`.
- **Partitioned Logs (`Kafka`, `Kinesis`)**: Combine durable DB storage with low-latency pub/sub. Topics split into ordered append-only **partitions** with monotonic **offsets** (total order within a partition, **no order across partitions**). Consumer groups assign one consumer per partition (max parallelism = partition count; slow messages cause **head-of-line blocking**). Disk acts as a ring buffer (e.g., `6 TB` at `150 MB/s` fills in `~11 hours` at peak rate—typically days/weeks); throughput is independent of retention; consumers can replay from any past offset to test or rebuild derived views.

### Databases & Streams: Keeping Systems in Sync

**Dual writes** (app writes DB, then writes cache/Elasticsearch) fail permanently due to concurrent interleaving (`Client 1` and `Client 2` applied in opposite order across DB and index—no error reported) and partial failures. Fix: establish **one system of record** and propagate changes via an ordered log:

- **Change Data Capture (CDC)**: Stream DB commits in order (`Debezium` for `MySQL` binlog / `PostgreSQL` WAL logical decoding, `Oracle GoldenGate`; superior to brittle triggers). Initial indexing uses a consistent snapshot linked to an exact log offset, or **log compaction** (`cleanup.policy=compact`, retaining latest value per key + deletion tombstones) so new consumers read from offset `0`.
- **Event Sourcing**: Application explicitly appends immutable business-intent events (`"student cancelled enrollment"`), rather than low-level DB row diffs. **Commands** are validated synchronously before acceptance; once accepted they become immutable **events** that consumers cannot reject. Enables **CQRS** (separate write and read models; build new views in parallel without risky migrations), complete audit trails, and rich behavioral history (e.g., cart removals).
- *"Truth is the log; the database is a cache of latest values."* State is the time integral of the stream; change log is the derivative of state.

### Reasoning About Time & Windowing

Always window by **event time** (when the event occurred), never **processing time** (machine wall clock—redeploy backlogs create fake traffic spikes and replays yield different metrics). Because late **stragglers** mean a window is never provably complete, either drop them (count + alert) or emit corrected updates. For offline mobile clients with untrusted clocks, record 3 timestamps `(event_ts_device, send_ts_device, recv_ts_server)` and adjust `event_ts` by `(recv_ts_server - send_ts_device)`.

| Window Type | Behavior | Example |
|---|---|---|
| **Tumbling** | Fixed-width, non-overlapping; each event in 1 window | Every minute: `10:03:00–10:03:59` |
| **Hopping** | Fixed-width, overlapping for smoothing | `5 min` window stepping every `1 min` |
| **Sliding** | All events within `delta` of each other | `5 min`: `10:03:39` and `10:08:12` share a window |
| **Session** | Variable-width; closes after inactivity gap | Ends after `30 min` of user silence |

### Stream Joins & Fault Tolerance

- **Stream–stream** (e.g., search + click): Maintain indexed state across a time window (e.g., 1 hr); emit match or timeout non-click.
- **Stream–table** (enriching events with profiles): Keep a local DB table replica updated via **CDC**—avoid remote DB lookups per event.
- **Table–table** (Twitter timeline): Join two change streams to maintain a materialized view (new tweets + follow/unfollow events).
- **Time-dependent joins**: Joining streams at differing speeds makes historical replays non-deterministic unless referencing immutable versioned records (slowly changing dimensions—disables log compaction).
- **Fault tolerance & "Effectively-Once"**: Microbatching (`Spark Streaming`, ~1s batches) vs. Checkpoint barriers (`Flink`). Framework-internal checkpoints do not undo external side effects (emails, DB writes). Achieve true end-to-end **effectively-once** via:
  1. **Atomic commit** across output, state, and offset (`Kafka` transactions, `Google Dataflow`, `VoltDB`), OR
  2. **Idempotent writes**: Persist processed `event_id` (unique constraint) or Kafka offset alongside business state in the **same DB transaction**, combined with ordered replay, deterministic handlers, and fencing against zombie nodes.

## Trade-offs

### Batch vs. Stream

| Dimension | Batch | Stream |
|---|---|---|
| Acceptable latency | Hours or days | Seconds or minutes |
| Historical recomputation | Natural | Requires log replay + sufficient retention |
| Complex joins, ML training | Straightforward | Harder (state & watermark management) |
| Fraud alerts, cache/search sync | Too slow | Ideal |
| Operational complexity | Lower | Higher (state, checkpoints, lag) |

### Broker Comparison (Source Notes)

| Dimension | `Kafka` / `Kinesis` | `SQS Standard` | `SQS FIFO` | `RabbitMQ` |
|---|---|---|---|---|
| Model | Partitioned log | Queue | Ordered queue | AMQP broker |
| Ordering | Per partition | Best-effort (none guaranteed) | Per `MessageGroupId` | Per queue (lost on redelivery) |
| Delivery | At-least-once (or tx effectively-once) | At-least-once (duplicates possible) | 5-min deduplication | At-least-once |
| Replay | Yes, by offset | No | No | No (unless RabbitMQ Streams) |
| Best fit | CDC, event sourcing, fan-out, high throughput | Independent task queues, autoscaling | Ordered entity commands | Flexible routing, async RPC |

### Cross-System Synchronization

| Pattern | Assessment |
|---|---|
| Dual writes in app code | **Avoid**: non-atomic, permanent silent divergence |
| `2PC` / `XA` | Atomic but slow, amplifies outages, poorly supported |
| **Transactional Outbox + relay** | Atomic with source DB, simple, minimal infra |
| **CDC from WAL/binlog (`Debezium`)** | Zero app code changes, preserves commit order, runs `Kafka Connect` |
| Event sourcing | Strong auditability & CQRS views; reshapes entire app model |

## When to Use

- **Traditional broker (`JMS`/`AMQP`/`SQS`)**: Per-message processing is expensive, item-level parallelism matters, ordering across messages is unneeded.
- **Partitioned log (`Kafka`)**: High throughput, fast per-message handlers, ordering per entity key and replayability matter.
- **Stream processors**: `Flink` (barriers, event time, 2PC sinks), `Kafka Streams` (`RocksDB` local state + compacted changelog topics), `Spark Structured Streaming` (microbatch). **CDC**: `Debezium`, `DynamoDB Streams`, `MongoDB` change streams.

## Pitfalls

- **Consumer lag exceeding log retention**: Deleted segments cause silent event loss; alert on time-based lag (`ApproximateAgeOfOldestMessage` on SQS, oldest uncommitted offset age on Kafka).
- **Poison messages**: One permanently failing record blocks an entire Kafka partition; route unprocessable messages to a **Dead Letter Queue (DLQ)** with replay tooling.
- **Resizing Kafka partitions**: Increasing partitions shifts `hash(key) % N`, breaking per-entity message order.
- **SQS visibility timeout too short**: Exceeding visibility timeout during slow processing causes concurrent duplicate execution.
- **Event sourcing constraints**: Rapidly mutating small datasets bloat logs; GDPR/legal hard-deletion requires rewriting immutable history.
- **Checklist**: Every consumer is idempotent (`processed_events` PK or version check `WHERE version < :v`); entity ID chosen as message/group key; lag and oldest-message-age monitored; DLQ implemented; schema compatibility enforced via registry.
