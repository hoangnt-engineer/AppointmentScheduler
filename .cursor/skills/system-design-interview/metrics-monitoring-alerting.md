# Metrics Monitoring & Alerting System

## Problem & scope
- Internal system for a large company (not SaaS): collect operational metrics (CPU, memory, disk, requests/s, servers in a pool), store as time series, dashboards, alerts via email / phone / PagerDuty / webhook. Logs and distributed tracing are out of scope.
- Non-functional: scalable, low query latency, reliable (never miss critical alerts), flexible pipeline. Write-heavy and steady; reads spiky (dashboards, alert rules).

## Back-of-envelope
- 100M DAU, 1,000 pools x 100 machines x 100 metrics = ~10M metrics (series).
- Retention 1 year: raw 7 days, 1-minute resolution for 30 days, 1-hour resolution up to 1 year.
- InfluxDB benchmark: 8 cores / 32 GB handles >250,000 writes/s. Tier guide: >250k writes/s, >25 queries/s, >1M series needs 8+ vCPU, 32+ GB RAM.
- Facebook paper: >=85% of queries hit the last 26 hours of data.
- Supplementary (assumptions, 10 s scrape): ~1M samples/s, ~11 TB total with RF 2, ~24 TSDB nodes.

## High-level design
- Metrics source -> Metrics collector (pull or push) -> **Kafka** (partition by metric name) -> consumers (Flink/Storm/Spark) -> Time series DB.
- Query service (thin wrapper + cache) -> TSDB. Alerting system and Visualization (Grafana) both query via Query service.
- Data model: time series = metric name + labels (tags) + array of `<value, timestamp>`, e.g. `cpu.load host:i631,env:prod 1613707265 0.29`. Line protocol input (Prometheus/OpenTSDB style).
- Access pattern: a "rectangle" cutting across many series over a time range.
- Alerting flow: rule config (YAML) -> cache -> Alert manager -> periodic queries to Query service -> read/write Alert store (Cassandra) -> Kafka -> Alert consumer -> email/SMS/PagerDuty/HTTPS.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Storage | Build own / MySQL / Cassandra, Bigtable / TSDB | TSDB (InfluxDB, Prometheus). MySQL needs per-tag index, complex SQL for moving avg, poor under heavy writes. NoSQL needs deep schema expertise. TSDB: fast writes, own query language, fewer servers, built-in retention/aggregation. |
| Collection | Pull vs push | Pull (Prometheus): easy debug via `/metrics`, free health check, authentic targets. Push (CloudWatch, Graphite): short-lived jobs, firewalls/multi-DC, UDP possible. Large orgs support both (serverless can't run agents). |
| Pool of pull collectors | Static list vs service discovery; duplicates | Service discovery (etcd/ZooKeeper) for endpoints; consistent hash ring so exactly one collector pulls each server. |
| Buffering | Direct to TSDB vs Kafka | Kafka: reliable, scalable queue, decouples collection from processing, retains data when DB is down. Cost: another system to operate. Gorilla-style in-memory TSDB is an alternative. |
| Aggregation point | Agent / ingestion pipeline / query side | Agent: cheap, only simple counters. Pipeline (Flink): far fewer writes, but late events hard, loses raw data. Query side: no data loss, slow queries. |
| Query layer | Query service + cache vs TSDB's own interface | Service decouples TSDB from clients; skippable since Grafana/alerting have TSDB plugins. |
| Alerting/Dashboard | Build vs buy | Buy (Grafana, existing alert managers); hard to justify building. |

## Deep dive
- **Pull**: collector gets targets (pull interval, IP, timeout, retry) from service discovery; pulls HTTP `/metrics` exposed by a client library. Short batch jobs need a push gateway.
- **Push**: agent on each server collects and pushes periodically, can pre-aggregate counters. Collectors in an auto-scaling cluster behind LB (scale on CPU). Local buffering is risky in auto-scaling groups (servers rotate).
- **Kafka scaling**: partitions by throughput; partition by metric name, then by tag; prioritize critical metrics.
- **Space saving**: (1) double-delta encoding: store base timestamp then deltas (1610087371, 10, 10, 9, 11), ~4 bits instead of 32; (2) downsampling by per-metric rule (e.g. 10 s -> 30 s: 19:00:00-19:00:20 values 10,16,20 -> avg 19; next three -> 25); (3) cold storage for inactive data.
- **Why no SQL**: time series queries (e.g. exponential moving average) are huge in SQL, 4 lines in Flux (`range |> filter |> exponentialMovingAverage`).
- **Alert manager** does: filter/merge/dedupe (3 disk_usage>90% events on Instance 1 become 1 alert), access control, retry (at-least-once). Alert store tracks states inactive / pending / firing / resolved.
- Rule example:
```yaml
- alert: instance_down
  expr: up == 0
  for: 5m
  labels: { severity: page }
```
- InfluxDB indexes labels, so keep label cardinality low.

## Pitfalls & bottlenecks
- Two collectors pulling the same server -> duplicate data (fix with consistent hashing).
- TSDB down without a queue = lost data.
- Ingestion-side aggregation: late events and lost raw data.
- Push: missing metrics may be network, not a dead server; need whitelist/auth.
- High label cardinality blows up TSDB index (supplementary: e.g. `user_id`/`request_id` labels; enforce per-tenant series limits).
- Supplementary: alert storms need grouping/inhibition; dashboard load spikes during incidents; downsampling must keep min/max/sum/count (avg of avg is wrong); monitor the monitor with a dead man's switch.

## Interview talking points
- Metrics are time series: write-heavy, bursty reads, so TSDB, not MySQL; name + labels, low cardinality.
- Pull vs push table, with service discovery and consistent hashing for the collector pool.
- Kafka between collector and TSDB (partition by metric name) to survive DB outages.
- Double-delta, downsampling 7 d / 30 d / 1 y, cold storage.
- 7-step alert flow, dedupe, at-least-once; know when to buy (Grafana, alert manager).
- Expect: "why for: 5m?", "who monitors the monitor?", "a team added a high-cardinality label".
