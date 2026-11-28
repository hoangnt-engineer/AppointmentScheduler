---
name: system-design-interview
description: System design reference distilled from Alex Xu's System Design Interview vol 1 and 2 (25 case studies plus patterns, building blocks and numbers). Use when designing or reviewing a large-scale backend system, doing back-of-envelope capacity estimates, choosing caches, queues, databases or sharding, or preparing for a system design interview. Covers rate limiter, consistent hashing, key-value store, unique IDs, URL shortener, crawler, notifications, news feed, chat, autocomplete, YouTube, Google Drive, proximity, maps, message queue, metrics, ad clicks, hotel booking, email, S3, leaderboard, payments, wallet, stock exchange.
disable-model-invocation: true
---

# System Design Interview

## How to use

- **Designing a system**: follow the 4-step framework below, find the closest case study in the table, then reuse its "Key decisions & trade-offs" table.
- **Reviewing a design**: check it against the checklist below and [recurring-patterns.md](recurring-patterns.md); look for missing failure handling, idempotency and monitoring.
- **Interview prep**: drill with [interview-questions.md](interview-questions.md); practice the case studies by stating requirements, numbers, design, then trade-offs.
- Numbers in the files come from the source; the source marks some extensions as assumptions. Treat those as examples, not facts.

## 4-step framework (45-60 min)

1. **Understand and scope (3-10 min)**: core features, DAU, read/write ratio, latency, data scale. Write functional and non-functional requirements. Estimate QPS and storage.
2. **High-level design (10-15 min)**: client, LB, services, cache, DB, queue. APIs, data model, 1-2 main flows. Get buy-in.
3. **Deep dive (10-25 min)**: pick the 2-3 hardest components. State trade-offs.
4. **Wrap up (3-5 min)**: bottlenecks, failures, monitoring, what changes at 10x scale.

Details, scaling from one server, CAP and consistency levels, estimation formulas: [framework-and-estimation.md](framework-and-estimation.md).

## Find the closest case study

| Problem | Read | Key takeaway |
|---|---|---|
| Throttle API clients | [rate-limiter.md](rate-limiter.md) | Token bucket; shared Redis counters updated atomically |
| Spread keys, resize with minimal movement | [consistent-hashing.md](consistent-hashing.md) | Hash ring with virtual nodes |
| Dynamo-style KV store, tunable consistency | [key-value-store.md](key-value-store.md) | Ring + N replicas + quorum (`W+R>N`), vector clocks, gossip |
| Globally unique sortable IDs | [unique-id-generator.md](unique-id-generator.md) | Snowflake 1+41+5+5+12 bits; clock moving backward is the risk |
| Short links, redirects | [url-shortener.md](url-shortener.md) | Base62 7-char code from unique ID; 301 vs 302 trade-off |
| Large-scale crawling | [web-crawler.md](web-crawler.md) | Two-layer frontier (priority, politeness); content hash and bloom filter dedupe |
| Push, SMS, email delivery | [notification-system.md](notification-system.md) | Queue per channel; at-least-once with dedupe by event ID |
| Timeline, celebrity fan-out | [news-feed.md](news-feed.md) | Hybrid fan-out: push for most, pull for celebrities |
| 1:1 and group chat, presence | [chat-system.md](chat-system.md) | WebSocket, per-conversation message IDs, heartbeat presence |
| Typeahead, top-k queries | [search-autocomplete.md](search-autocomplete.md) | Periodically rebuilt trie with cached top-k per node |
| Video upload and streaming | [youtube.md](youtube.md) | Pre-signed upload, DAG transcoding, CDN only for popular videos |
| File sync, storage | [google-drive.md](google-drive.md) | 4 MB hashed blocks, delta sync, strongly consistent metadata |
| Nearby places | [proximity-service.md](proximity-service.md) | Geohash or quadtree; query own cell plus 8 neighbors |
| Real-time nearby friends | [nearby-friends.md](nearby-friends.md) | Redis location cache with TTL, pub/sub per user |
| Maps, routing, tiles | [google-maps.md](google-maps.md) | Precomputed tiles via CDN, hierarchical routing tiles, batched location ingest |
| Kafka-style queue | [distributed-message-queue.md](distributed-message-queue.md) | Append-only WAL, partitions, consumer groups, ack level sets semantics |
| Metrics and alerting | [metrics-monitoring-alerting.md](metrics-monitoring-alerting.md) | TSDB, queue between collectors and storage, downsampling |
| Billing-grade streaming counts | [ad-click-aggregation.md](ad-click-aggregation.md) | Raw + aggregated data, watermarks, exactly-once, reconciliation |
| Booking, double-booking races | [hotel-reservation.md](hotel-reservation.md) | Idempotency key, optimistic lock or CHECK constraint, shard by hotel |
| Gmail-scale mail | [distributed-email-service.md](distributed-email-service.md) | Queue-based paths, metadata DB by user, attachments in object store |
| Blob store, durability | [s3-object-storage.md](s3-object-storage.md) | Metadata separate from immutable data; replication vs erasure coding 8+4 |
| Real-time ranking | [gaming-leaderboard.md](gaming-leaderboard.md) | Redis sorted set; score-range shards for exact rank |
| Payments, double charge | [payment-system.md](payment-system.md) | Hosted page, double-entry ledger, idempotency key, nightly reconciliation |
| Money transfer at 1M TPS | [digital-wallet.md](digital-wallet.md) | 2PC/TC-C/Saga, then event sourcing with Raft |
| Ultra-low-latency matching | [stock-exchange.md](stock-exchange.md) | Single pinned thread, sequencer, deterministic matching, event sourcing |

## Cross-cutting references

- [recurring-patterns.md](recurring-patterns.md): which pattern fits a new problem, with its usual pitfall
- [building-blocks.md](building-blocks.md): when to use or avoid each component (LB, cache, DB, queue, search, TSDB)
- [numbers-cheat-sheet.md](numbers-cheat-sheet.md): QPS and node formulas, latency, throughput, size and availability tables

## Design review checklist

- [ ] Requirements and scale (DAU, QPS, storage) stated before the design
- [ ] Read-heavy vs write-heavy identified; cache, replicas or sharding chosen with a reason
- [ ] Single points of failure removed; failure of each component discussed
- [ ] Consistency level chosen per data type (strong vs eventual) and justified
- [ ] Retries are safe: operations are idempotent or deduplicated
- [ ] Hot keys and hot partitions considered (celebrity, popular video)
- [ ] Async work goes through a queue; backlog and ordering handled
- [ ] Monitoring, alerting and reconciliation or repair paths exist
- [ ] At least two alternatives compared for each deep-dive decision
