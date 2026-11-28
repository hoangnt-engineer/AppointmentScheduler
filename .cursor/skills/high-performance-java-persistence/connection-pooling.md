# JDBC Connection Management and Pooling (Part I, ch. 2)

## Always use a connection pool
**Rule:** Use a `DataSource` with a pool (e.g. HikariCP), never `DriverManager.getConnection()` per request.

**Why:** `DriverManager` opens a physical connection each call (TCP handshake, auth, server memory). A pool returns a logical proxy; `close()` only marks it idle and the socket stays open. Pools are 2–4 orders of magnitude faster than opening connections. Source benchmark (open+close 1000 connections, avg ms): DBs 1.6–28.9 ms vs HikariCP 0.0035 ms. Oracle 11g XE even threw `ORA-12516` without a pool.

A pool is a bounded buffer: when requests exceed capacity you either drop (availability) or queue (response time). Most pools queue. **Always set a bounded wait timeout.** (Default 30 s is too long for web.)

**Pitfall (Oracle):** PL/SQL package public variables are session-scoped, not transaction-scoped; with pooling, values can leak to the next transaction. Reset before returning the connection.

## Sizing with Little's Law
`L = λ · W` (avg requests in system = arrival rate × avg time in system); valid only for a stable system.
- `W=100 ms, λ=50 req/s` → `L=5`: a pool of 5 serves the average load with no wait; a pool of 3 queues ~2 on average.
- Burst: pool throughput `μ = pool size / lease time` (5 / 0.1 s = 50 conn/s). If arrivals exceed `μ`, a queue forms: 150 req in 1 s → 100 wait 2 more seconds; 250 req/s for 3 s = 750 requests → 15 s to drain, last request waits ~14 s.
- Theory gives only an initial estimate; real size must come from metrics.

## Measure with p99/max (FlexyPool / Micrometer)
Metrics to watch: concurrent connection requests, concurrent connections, max pool size, acquisition time, retry attempts, **lease time**.
- Read **p99 and max, not the average** (batch-job experiment: avg concurrent connections ≈ 1.5, p99 showed 3–5 needed, max confirmed 5; one transaction held a connection >35 s).
- Enable idle timeout so idle connections return to others.
- Long lease time → others wait and locks are held longer (raises `α`). Fix: index slow queries, or split big transactions into smaller ones.
- Web users hate waiting; batch jobs tolerate retries.
- Experiment config: min 0, max 1, acquisition timeout 1 s (lower than default 30 s for fast reaction), `maxOverflow` 4, 30 retries.

## HikariCP in Spring Boot (from the summarizer's addendum)
```properties
spring.datasource.hikari.maximum-pool-size=20            # from Little's Law, confirm with p99
spring.datasource.hikari.minimum-idle=20                 # = max: fixed-size pool
spring.datasource.hikari.connection-timeout=2000         # ms; default 30000 too long for web
spring.datasource.hikari.max-lifetime=1800000            # shorter than DB/proxy/firewall timeouts
spring.datasource.hikari.leak-detection-threshold=10000  # log stack trace if held >10 s
spring.datasource.hikari.auto-commit=false
spring.jpa.properties.hibernate.connection.provider_disables_autocommit=true
```
The last two: pool disables auto-commit and tells Hibernate, so Hibernate doesn't call `setAutoCommit(false)` per transaction and can acquire the connection lazily (Hibernate 5.2.10+).

## Pool sizing strategies
| Situation | Strategy |
|---|---|
| Web API, short requests | small fixed pool (10–30), short timeout (1–3 s), fail fast |
| Batch job | small pool, long timeout + retry (waiting beats dropping) |
| Many instances (Kubernetes) | `pods × max pool < DB max_connections`, leave room for autoscale, migrations, admin |
| Many small clients (serverless, many services) | add DB-side pooler such as PgBouncer in transaction mode |
| Mixed workloads | separate pools for web and jobs |

Worked example (10 pods → one PostgreSQL): 600 req/s × 0.04 s = 24 busy connections avg; ×3 burst ≈ 72; /10 pods ≈ 8 → set max 10 per pod (100 total; 20 pods autoscaled → 200, so lower max or add PgBouncer if `max_connections=200`).

## Metrics and alerts (Micrometer/HikariCP)
| Metric | Alert when |
|---|---|
| `hikaricp_connections_pending` | > 0 for minutes |
| `hikaricp_connections_acquire_seconds` p99 | > 50 ms for web API |
| `hikaricp_connections_usage_seconds` p99/max | max > a few seconds: long transaction |
| `hikaricp_connections_timeout_total` | any increase |
| `hikaricp_connections_active / max` | > 80% regularly |

## Checklist
- No HTTP, Kafka, S3 call or sleep inside a transaction.
- Leak detection enabled in test/staging.
- Sum of connections of all instances < DB limit.
- Dashboards show p99 acquire time and max usage time, not just averages.
