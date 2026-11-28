# Ad Click Event Aggregation

## Problem & scope
- Count ad clicks at Facebook/Google scale; results drive advertiser billing, so correctness beats speed. Input: click events appended to log files on many servers (`ad_id, click_timestamp, user_id, ip, country`).
- Queries: (1) clicks for an `ad_id` in the last M minutes; (2) top 100 most-clicked ads in the last minute (M and N configurable, aggregated every minute); (3) filter both by `ip`, `user_id`, `country`.
- Edge cases: late events, duplicate events, partial system failure (must recover). End-to-end latency of a few minutes is OK (RTB's <1 s is a different requirement).

## Back-of-envelope
- 1B DAU x 1 click/day = 1B clicks/day; 2M ads; 30% yearly growth (traffic doubles in ~3 years).
- Avg QPS = 10^9 / 10^5 = 10,000; peak = 5x = 50,000.
- 0.1 KB/event -> 100 GB/day, ~3 TB/month.

## High-level design
- Log watcher -> **Message queue 1** (raw clicks) -> two consumers: Database writer -> Raw data DB; and Data aggregation service (ad count + top 100 each minute) -> **Message queue 2** (`(ad_id, click_minute, count)` and `(update_time_minute, most_clicked_ads)`) -> Database writer -> Aggregation DB. Query service reads Aggregation DB.
- Second queue enables end-to-end exactly-once (queue 1, aggregation, queue 2 in one atomic commit) and decouples components.
- APIs: `GET /v1/ads/{:ad_id}/aggregated_count` (from, to, filter) and `GET /v1/ads/popular_ads` (count, window, filter).
- Data: raw table; aggregated `(ad_id, click_minute, filter_id, count)`; filter table `(filter_id, region, IP, user_id)`; `most_clicked_ads(window_size, update_time_minute, most_clicked_ads JSON)`.
- Final design adds Recalculation service (raw DB -> separate aggregation service -> queue 2) and Reconciliation (compares raw vs aggregated).

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| What to store | Raw only / aggregated only / both | Both. Raw: recompute, debug, backup (old raw to cold storage). Aggregated: small and fast; derived so lossy. |
| Raw DB | Relational / Cassandra, InfluxDB / S3 columnar (ORC, Parquet, Avro) | Cassandra (write-heavy, time-range). Aggregated DB: same type (read + write heavy time series). |
| Pipeline | Synchronous vs async via Kafka | Async with two queues: avoids OOM/stall from producer-consumer mismatch. |
| Batch vs streaming | Batch / streaming / both | Both: streaming for near-real-time, batch for historical backup. |
| Architecture | Lambda (batch + streaming layers) vs Kappa | Kappa: one codebase; stream engine also handles recalculation (source = raw data). |
| Time basis | Event time vs processing time | Event time (accuracy). Costs: client clock skew/fraud. Add watermark. |
| Window types | Tumbling / sliding | Tumbling for per-minute counts; sliding for top N in last M minutes. |
| Watermark | Long vs short | Long catches later events but adds latency; short is faster but less accurate. Very late events fixed by reconciliation. |
| Filtering | Star schema pre-aggregation | Pre-aggregate per defined filter dimension: fast, reuses service; bucket count explodes with many filters. |
| Delivery | at-least-once vs exactly-once | Exactly-once: a few % error can be millions of dollars. |

## Deep dive
- **Aggregation DAG (map-reduce-reduce)**: Map cleans/normalizes and routes by `ad_id % N` (don't subscribe nodes straight to Kafka partitions; same ad may span partitions). Aggregate counts in memory per minute and keeps a local top-N heap. Reduce merges heaps (e.g. 3 nodes x top 3 = 9 candidates -> top 3). Intermediates in memory; TCP or shared memory between nodes.
- **Offset-handling options**: (0) ack upstream last, crash at step 6 = re-read from 100 = duplicates. (1) save offset before sending result = data loss if send fails. (2) save offset after downstream ack = duplicates if crash before saving. (3) wrap send result + save offset + ack in a distributed transaction -> exactly-once (Flink end-to-end).
- **Watermark**: 15 s extension (tunable) to tumbling window so events landing just after the edge are counted.
- **Recalculation**: batch job reads raw, feeds a dedicated aggregation service, results go to queue 2 so live path is unaffected.
- **Fault tolerance**: snapshot state (upstream offset + in-memory data such as top N in last M minutes) to snapshot storage; new node restores snapshot then replays Kafka after it.
- **Hotspot**: overloaded node asks resource manager for extra aggregation nodes, splits events into groups (e.g. 300 events -> 3x100), writes results back to the original node, then Reduce. Advanced: Global-Local Aggregation, Split Distinct Aggregation (Flink).
- **Scaling**: consumers via consumer-group rebalance (hundreds can take minutes: scale off-peak); hash key = `ad_id`; pre-provision partitions; split topics by geography or ad type. Aggregation: multi-threaded per ad range, or YARN-style processes. Cassandra: virtual nodes auto-rebalance.
- **Monitoring**: per-stage timestamps for latency, Kafka records-lag, CPU/disk/JVM on aggregation nodes. **Reconciliation**: end-of-day batch sorts raw by event time per partition (smaller window, e.g. 1 h, for precision) and compares with real-time results.
- **Alternative design**: Hive + Elasticsearch (queries) + ClickHouse/Druid (OLAP), risk-control engine before Hive.

## Pitfalls & bottlenecks
- Crash between ack and offset save yields duplicates or loss (see options above).
- Client-supplied timestamps can be wrong or gamed; duplicates from client resends (fraud systems handle those) vs server crash.
- Hot ads from large advertisers skew partitions.
- Changing partition count remaps keys.
- In-memory state lost on crash without snapshots; full Kafka replay is too slow.
- Supplementary (not in book core): `count = count + n` writes are not idempotent, so upsert absolute window values; expose provisional vs final status in API; click fraud flagged but not deleted.

## Interview talking points
- Numbers: 10,000 avg QPS, 50,000 peak, 100 GB/day.
- Store raw + aggregated and explain why; two Kafka queues.
- DAG with local heaps for top N; star schema for filters.
- Event time + watermark; tumbling vs sliding; Lambda vs Kappa.
- Walk offset-commit options to exactly-once via distributed transaction; hotspot, snapshots, end-of-day reconciliation.
- Expect: "late events?", "how do you prove numbers are right?" (reconciliation).
