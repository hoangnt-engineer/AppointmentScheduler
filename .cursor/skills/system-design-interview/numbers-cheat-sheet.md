# Numbers Cheat Sheet

Latency, throughput, size tables and availability math are general rules of thumb (order of magnitude). The per-chapter table is exact from the source.

## Quick conversions
| Item | Value |
|---|---|
| Seconds per day | 86,400 ≈ 10^5 |
| Seconds per month / year | ≈ 2.5 x 10^6 / ≈ 3 x 10^7 |
| Peak QPS | 2-5x average |
| 1M requests/day | ≈ 12 QPS |
| 1B requests/day | ≈ 12,000 QPS |
| Concurrent users | often assume ~10% of DAU (ch.18) |
| Base62, length 7 | ≈ 3.5 trillion codes |
| Snowflake | 1+41+5+5+12 bits; 69 years; 4,096 IDs/ms/machine |
| One WebSocket connection | ~10 KB RAM |
| HDD 7200 rpm | 100-150 random IOPS (ch.25) |

Formula: QPS = (DAU x actions/user/day) / 86,400; peak = QPS x (2-5); storage/day = events/day x bytes/event; nodes = ops/s / per-node ops/s, then add 2-3x safety margin.

## Latency (approximate)
| Operation | Time |
|---|---|
| L1 cache / RAM | ~1 ns / ~100 ns |
| Random 4 KB read, NVMe SSD | ~20-100 µs |
| Round trip within same DC | ~0.5 ms |
| Redis GET over network | ~0.2-1 ms |
| Simple indexed DB query | ~1-5 ms |
| HDD seek | ~10 ms |
| Kafka produce, acks=all | ~5-20 ms |
| Round trip between two AZs | ~1-2 ms |
| Round trip between continents | ~100-150 ms |
| User perceives "instant" | ~100 ms |

## Throughput rules of thumb (one commodity node)
| Component | Approx per node | Note |
|---|---|---|
| PostgreSQL / MySQL | few thousand to >10,000 QPS simple queries | Transactional writes much lower; ch.28 assumes 1,000 TPS/node |
| Redis | ~100,000 ops/s | Single-threaded commands; pipelining reaches several hundred thousand |
| Kafka partition | tens of MB/s | Broker hundreds of MB/s; scales with partitions |
| Cassandra | few thousand to tens of thousands writes/s | Writes cheaper than reads (LSM) |
| Stateless app server | hundreds to few thousand RPS | Depends on logic and downstream I/O |
| WebSocket server | hundreds of thousands of connections | Limited by RAM and file descriptors |
| InfluxDB (8 core, 32 GB) | >250,000 writes/s | ch.21 |
| Sequential disk read (RAID) | hundreds of MB/s | ch.20; random much slower |
| 10 Gbps network | ~1.25 GB/s | 60-70% usable in practice |

## Storage units and common sizes
| Unit | Bytes |
|---|---|
| KB / MB / GB | 10^3 / 10^6 / 10^9 |
| TB / PB / EB | 10^12 / 10^15 / 10^18 |

Rules: 1M x 1 KB = 1 GB; 1B x 1 KB = 1 TB; 1B x 1 MB = 1 PB.

| Item | Size |
|---|---|
| UUID | 16 B |
| Snowflake ID, timestamp, bigint | 8 B |
| Tweet (280 chars + metadata) | ~300 B text, ~1 KB with metadata |
| Average URL | 100 B (ch.09) |
| Search query | 20 B (ch.14) |
| Ad click event | 0.1 KB (ch.22) |
| Leaderboard entry | 26 B (ch.26) |
| S3 object metadata | ~1 KB (ch.25) |
| Key-value pair | < 10 KB (ch.07) |
| Email metadata | 50 KB (ch.24) |
| Map tile 256x256 PNG | ~100 KB (ch.19) |
| Photo | ~200 KB - 1 MB |
| Web page | 500 KB (ch.10) |
| 1 min HD video | tens of MB (1080p ~5 Mbps ≈ 40 MB) |
| Average uploaded video | 300 MB (ch.15) |

## Availability and downtime
| SLA | Per year | Per month | Per day |
|---|---|---|---|
| 99% | 3.65 days | 7.3 h | 14.4 min |
| 99.5% | 1.83 days | 3.65 h | 7.2 min |
| 99.9% | 8.77 h | 43.8 min | 1.44 min |
| 99.95% | 4.38 h | 21.9 min | 43 s |
| 99.99% | 52.6 min | 4.38 min | 8.64 s (ch.29) |
| 99.999% | 5.26 min | 26 s | 0.86 s |

- Serial dependencies multiply: three 99.9% components in sequence = 0.999^3 ≈ 99.7%.
- Parallel (redundant): 1 - (1 - a)^n; two independent 99% copies = 99.99%. Redundancy only helps if failures are independent.

## Numbers in the chapters (from the source)
| Chapter | Assumption | Key numbers |
|---|---|---|
| 05 Rate limiter | no estimate | Sliding window counter error 0.003% (Cloudflare) |
| 06 Consistent hashing | SHA-1 ring | 100 vnodes skew ~10%, 200 ~5% |
| 07 KV store | pairs < 10 KB | N=3, W=R=2 common |
| 08 Unique ID | 10,000 IDs/s | Snowflake 4,096 IDs/ms/machine, 69 years |
| 09 URL shortener | 100M URLs/day, 10 yrs | 1,160 writes/s, 11,600 reads/s, 365B records, 36.5 TB, 7-char code |
| 10 Web crawler | 1B pages/month, 500 KB/page | 400 pages/s (peak 800), 500 TB/month, 30 PB / 5 yrs |
| 11 Notification | per day | 10M push, 1M SMS, 5M email |
| 12 News feed | 10M DAU | max 5,000 friends |
| 13 Chat | 50M DAU, groups <= 100 | 1M connections x 10 KB ≈ 10 GB; heartbeat 5 s, offline after 30 s |
| 14 Autocomplete | 10M DAU, 10 queries/day, 20 B | ~24,000 QPS (peak 48,000), 0.4 GB new data/day |
| 15 YouTube | 5M DAU, 10% upload 300 MB | 150 TB/day, CDN ~150,000 USD/day |
| 16 Google Drive | 50M users, 10M DAU, 10 GB/user | 500 PB allocated, ~240 uploads/s (peak 480), 4 MB blocks |
| 17 Proximity | 100M DAU, 200M businesses | 5,000 search QPS, quadtree ~1.71 GB, max radius 20 km |
| 18 Nearby friends | 10M concurrent, 400 friends, 30 s/update | 334,000 updates/s, ~14M forwards/s, ~140 Redis pub/sub servers |
| 19 Google Maps | 1B DAU, 35 min/week | ~100 PB tiles, 200,000 location QPS (peak 1M), ~312 MB/s per POP |
| 20 Message queue | retain 2 weeks | Sequential disk hundreds of MB/s |
| 21 Metrics | 1,000 pools x 100 machines x 100 metrics | ~10M metrics; raw 7 d, 1 min 30 d, 1 h 1 yr; 85% of queries in last 26 h |
| 22 Ad click | 1B clicks/day, 0.1 KB | 10,000 QPS (peak 50,000), 100 GB/day, ~3 TB/month |
| 23 Hotel | 5,000 hotels, 1M rooms | ~240,000 bookings/day, ~3 TPS, funnel 300/30/3 QPS, 73M inventory rows |
| 24 Email | 1B users, send 10, receive 40/day | 100,000 send QPS, 730 PB metadata/yr, 1,460 PB attachments/yr |
| 25 S3 | 100 PB, 20/60/20 small/medium/large | 0.68B objects, 0.68 TB metadata; 3 copies = 6 nines, EC 8+4 = 11 nines |
| 26 Leaderboard | 5M DAU, 25M MAU | 2,500 updates/s peak, 650 MB for 25M users |
| 27 Payment | 1M txns/day | ≈ 10 TPS; correctness over throughput |
| 28 Wallet | 1M TPS transfers | 2M ops/s; ~2,000 nodes at 1,000 TPS/node; 99.99% |
| 29 Stock exchange | 100 symbols, 1B orders/day, 6.5 h | 43,000 QPS, peak 215,000; 8.64 s downtime/day |
