# Reliability, Scalability, and Maintainability (Chapter 1)

Modern applications compose databases, caches (`Memcached`, `Redis`), search indexes (`Elasticsearch`, `OpenSearch`), message queues, and batch/stream processors. Once application code keeps caches and indexes in sync with a database, you have designed a specialized data system.

## Concept

### Reliability: Faults vs. Failures

- **Fault**: One component deviates from its specification (disk dies, process crashes).
- **Failure**: The whole system stops serving users. Goal: build fault-tolerance mechanisms so faults do not become failures.
- **Security exception**: Leaked data cannot be undone; prevent rather than tolerate.
- **Fault injection**: Deliberately trigger faults in production-like environments (e.g., Netflix Chaos Monkey) so recovery paths stay exercised.

| Fault Class | Characteristics | Handling Strategy |
|---|---|---|
| Hardware | Random, largely independent. Disk MTTF is 10–50 years, so a 10,000-disk cluster averages ~1 disk failure/day. | Shift from RAID/dual power to software tolerating whole-machine loss and supporting rolling upgrades. |
| Software | Systematic and correlated across nodes: bad input crashes every instance (e.g., Linux leap-second bug on June 30, 2012), runaway resource leaks, slow dependencies, cascading failures. | Verify assumptions, test thoroughly, isolate processes, allow crash-and-restart, monitor, self-check invariants (messages in == messages out). |
| Human | Operator configuration errors are the top outage cause; hardware contributes only 10–25% of incidents. | Good APIs/admin UIs, production-like sandboxes, multi-tier tests, fast rollback, canary rollouts, recomputation tools, detailed telemetry. |

### Scalability & Load Parameters

"System X is scalable" is meaningless without specifying which load parameters grow and what options address them (req/s, read/write ratio, concurrent users, cache hit rate, distribution skew).

**Twitter Home Timeline Case Study (Nov 2012)**:
- **Load**: `4,600 tweets/s` average (`>12,000/s` peak) vs. `300,000 timeline reads/s`.
- **Approach 1 (Join on read)**: Insert into global `tweets` table; timeline read runs `JOIN` across `tweets`, `users`, and `follows`. Early Twitter could not keep up with reads.
- **Approach 2 (Fan-out on write)**: Maintain per-follower timeline mailbox caches; write inserts into every follower's cache. At avg 75 followers, `4,600 tweets/s` becomes `345,000 cache writes/s`, making reads nearly free. Breaks for celebrities with `>30M` followers (30M writes within a 5s delivery target).
- **Hybrid solution**: Fan-out on write for regular users; merge celebrity tweets at read time. Key load parameter: distribution of follower counts per user.

### Performance Metrics: Percentiles Over Averages

- **Batch systems** optimize **throughput**; **online systems** optimize **response time** (client-visible, includes network and server queuing) vs. **latency** (time waiting to be serviced).
- Response time is a distribution affected by context switches, TCP packet loss, GC pauses, and page faults:
  - `p50` (median): typical user experience.
  - `p95`, `p99`, `p999`: **tail latency** thresholds.
- **Amazon**: Internal SLAs target `p999` because slowest requests belong to customers with the most data (highest-value customers). Measured `+100 ms` latency causing `-1%` sales; `p99.99` is usually too costly to optimize.
- **Example SLA**: Service considered healthy if median `< 200 ms` and `p99 < 1 s`, met `99.9%` of the time.
- **Tail latency amplification**: If one user request fans out in parallel to `N` backend services and waits for the slowest, even `1%` slow responses per service yields roughly `1 - 0.99^N ≈ 10%` slow end-user requests at `N = 10` (formula from source summary notes).

### Maintainability

Most software cost is post-launch maintenance:
- **Operability**: Make routine ops easy via monitoring, automation, no single-machine dependency, clear docs, sane overridable defaults, self-healing with manual override, predictable behavior.
- **Simplicity**: Eliminate accidental complexity (complexity from implementation rather than the problem) using clean abstractions (e.g., SQL hiding disk layout, concurrency, crash recovery).
- **Evolvability**: Ease of refactoring as requirements shift (e.g., migrating Twitter from Approach 1 to Approach 2).

## Trade-offs

- **Fan-out on write vs. read**: Trade write amplification (`345k writes/s`) for cheap reads (`300k reads/s`); reverse when fan-out cardinality explodes (`>30M` followers).
- **Scale up vs. scale out**: A few strong machines often outperform many small VMs. Stateless services scale out trivially; stateful databases are far harder to distribute—scale up a single node until cost or availability forces partitioning.
- **Load shape vs. raw throughput**: `100,000 req/s × 1 KB` and `3 req/min × 2 GB` have equal throughput but completely different architectures.
- **Early-stage velocity**: Iterating quickly on product features beats premature scaling for hypothetical load.

## When to Use

| Scenario | Recommended Approach | Rationale |
|---|---|---|
| Stateless services (API, web) | Scale out behind a load balancer | Adding instances needs no state synchronization |
| Database < few TB, moderate write load | Scale up + read replicas | Keeps transactions and `JOIN`s simple |
| Writes exceed one node, or multi-region required | Partitioned scale-out (see [partitioning.md](partitioning.md)) | Necessary beyond single-node limits; loses cross-partition `JOIN`s/tx |
| Unpredictable spiky traffic | Elastic autoscaling | Saves cost at the expense of higher operational complexity |
| New product with unknown load | Single database, simple architecture | Feature iteration speed beats premature optimization |

### Product Mapping (Source Notes)

| Building Block | Common Products |
|---|---|
| System-of-record DB | `PostgreSQL`, `MySQL`, `Aurora`, `SQL Server` |
| Cache | `Redis`, `Memcached`, `ElastiCache` |
| Search index | `Elasticsearch`, `OpenSearch` |
| Queue / Stream | `Kafka`, `SQS`, `RabbitMQ`, `Kinesis` |
| Batch / Analytics | `Spark`, `BigQuery`, `Redshift`, `Snowflake` |
| Percentile Measurement | `Prometheus histogram`, `HdrHistogram`, `Datadog distribution` |

## Pitfalls

- **Overly rigid admin guardrails**: Operators work around overly restrictive UIs; design interfaces so doing the right thing is easiest.
- **Averaging percentiles**: Averaging `p99` across hosts or time intervals is mathematically invalid; merge histograms (`HdrHistogram`, `t-digest`, forward decay).
- **Measuring only server-side latency**: Client-side response time captures server head-of-line queuing, which often dominates tail latency.
- **Coordinated omission in load tests**: Load generators that wait for a response before sending the next request keep queues artificially short; send requests independently of responses.
- **Order-of-magnitude assumptions**: An architecture built for 1× load typically breaks at 10×.
- **Cascading & correlated failures**: Unchecked retries amplify slowdowns into outages (require timeouts, backoff, circuit breakers); identical software/config bugs defeat redundancy (require canary rollouts).

### Production Checklist

- Define SLOs using percentiles (e.g., `p99 < 500 ms` 99.9% of the time) measured from the client side.
- Identify primary load parameters and graph them on dashboards.
- Ensure fast rollback and canary rollout on every deploy.
- Test killing nodes in a production-like staging/prod environment (chaos tests).
- Eliminate undocumented single points of failure and maintain runbooks for common incidents.
