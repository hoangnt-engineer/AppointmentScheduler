---
name: designing-data-intensive-applications
description: Applies Martin Kleppmann's Designing Data-Intensive Applications (DDIA) principles to design and review data-intensive architectures. Use for system design, choosing a database or storage engine, replication, partitioning/sharding, transactions and isolation levels, consistency, consensus, handling distributed systems failures, event logs/Kafka, batch vs stream processing, schema evolution/encoding, or when the user mentions DDIA or Kleppmann.
disable-model-invocation: true
---

# Designing Data-Intensive Applications

Decision and review guide distilled from Martin Kleppmann's *Designing Data-Intensive Applications* (plus practical PostgreSQL, Kafka, and SQS integration patterns from the source notes).

## How to Use

- **Making design decisions**: Quantify load parameters, access patterns, and integrity vs. timeliness constraints first. Use the Quick Decision Table below to narrow options, then read the linked reference file(s) for internal mechanisms, thresholds, and product mappings.
- **Reviewing an architecture**: Audit the design against the Cross-Cutting Principles and Architecture Review Checklist below, then read the relevant reference files to inspect failure modes (replication lag, write skew, clock skew, dual writes, compaction debt) and verify mitigations.

## Cross-Cutting Principles

- **System of record vs. derived data**: Keep one authoritative source of truth; derive caches, search indexes, and warehouses asynchronously from an ordered log so they are deterministic and rebuildable.
- **Read vs. write trade-off**: Do extra work at write time (indexes, fan-out, materialized views) for fast reads, or defer work to read time for cheaper writes and flexible queries.
- **Consistency vs. availability and latency**: Stronger guarantees (linearizability, serializability) require coordination, which increases latency at all times and reduces availability during network partitions.
- **Timeliness vs. integrity**: Stale reads (timeliness) are temporary; lost, corrupted, or contradictory state (integrity) is permanent. Enforce integrity end-to-end via client IDs, constraints, and deterministic replay.
- **Start simple**: Keep data on a single relational database until cost, write throughput, or geographic availability forces distribution.

## Quick Decision Table

| Requirement / Problem | Options & Trade-offs | Reference |
|---|---|---|
| Quantifying load, tail latency, scaling strategy | Scale up + replica (< few TB) vs. partitioned scale-out; measure client-side p99 via histograms | [reliability-scalability-maintainability.md](reliability-scalability-maintainability.md) |
| Data modeling & query language | Document (1:N trees, locality) vs. Relational (N:1, N:M, JOINs) vs. Graph (variable-depth paths) | [data-models-and-query-languages.md](data-models-and-query-languages.md) |
| Storage engine & analytical indexing | B-tree (predictable reads, tx) vs. LSM-tree (high writes, compaction p99 risk) vs. Columnar (OLAP scans) | [storage-and-retrieval.md](storage-and-retrieval.md) |
| Schema evolution & data encoding | JSON/REST (public APIs) vs. Protobuf/gRPC (compact, field tags) vs. Avro + Registry (dynamic schemas) | [encoding-and-evolution.md](encoding-and-evolution.md) |
| Replication & read/write topology | Single-leader semi-sync (tx, lag anomalies) vs. Multi-leader (multi-DC, conflicts) vs. Leaderless quorums | [replication.md](replication.md) |
| Horizontal partitioning & secondary indexes | Hash (even spread, no ranges) vs. Key-range (ranges, hot spots); Local vs. Global secondary indexes | [partitioning.md](partitioning.md) |
| Concurrency control & isolation levels | Read Committed vs. Snapshot/MVCC (allows write skew) vs. Serializable (Serial, 2PL, SSI + retries) | [transactions.md](transactions.md) |
| Network faults, timeouts, clocks & locks | Monotonic clocks for timeouts, adaptive Phi Accrual, majority quorums, storage-checked fencing tokens | [distributed-systems-trouble.md](distributed-systems-trouble.md) |
| Consistency models, 2PC & consensus | Linearizability vs. Causal consistency; Raft/etcd/ZooKeeper vs. blocking 2PC/XA | [consistency-and-consensus.md](consistency-and-consensus.md) |
| Offline large-scale ETL & joins | Reducer sort-merge vs. Mapper broadcast/bucketed joins; Spark/Flink dataflow vs. MapReduce; atomic outputs | [batch-processing.md](batch-processing.md) |
| Event streaming, CDC & message delivery | AMQP/JMS vs. Kafka partitioned log; Outbox/CDC vs. dual writes; event-time windows & idempotent consumers | [stream-processing.md](stream-processing.md) |
| End-to-end correctness & unbundled systems | Single DB vs. unbundled log architecture; client `Idempotency-Key`; PostgreSQL/Kafka/SQS patterns | [future-of-data-systems.md](future-of-data-systems.md) |

## Architecture Review Checklist

- **Reliability**: No undocumented single points of failure; failover and chaos drills exercised with known RPO/RTO; backup restores tested regularly.
- **Scalability**: Primary load parameters tracked; SLOs defined on client-side percentiles (`p95`/`p99`/`p999`) aggregated via histograms; hot keys mitigated; rebalancing avoids `hash mod N`.
- **Maintainability**: System of record vs. derived data clearly separated; backward + forward schema compatibility enforced in CI; derived stores rebuildable via replay or batch.
- **Consistency**: Default DB isolation level verified against check-then-write flows (write skew/phantoms); read-after-write flows routed to primary or LSN-caught-up replicas; no dual writes.
- **Failure Handling**: All network/DB calls have bounded timeouts and jittered exponential backoff on transient errors only; write APIs and stream consumers are end-to-end idempotent; distributed locks carry storage-verified fencing tokens; lag and DLQ alerts configured.

## Reference Files

- Ch. 1 — Reliability, Scalability, Maintainability: [reliability-scalability-maintainability.md](reliability-scalability-maintainability.md)
- Ch. 2 — Data Models and Query Languages: [data-models-and-query-languages.md](data-models-and-query-languages.md)
- Ch. 3 — Storage and Retrieval: [storage-and-retrieval.md](storage-and-retrieval.md)
- Ch. 4 — Encoding and Evolution: [encoding-and-evolution.md](encoding-and-evolution.md)
- Ch. 5 — Replication: [replication.md](replication.md)
- Ch. 6 — Partitioning: [partitioning.md](partitioning.md)
- Ch. 7 — Transactions: [transactions.md](transactions.md)
- Ch. 8 — The Trouble with Distributed Systems: [distributed-systems-trouble.md](distributed-systems-trouble.md)
- Ch. 9 — Consistency and Consensus: [consistency-and-consensus.md](consistency-and-consensus.md)
- Ch. 10 — Batch Processing: [batch-processing.md](batch-processing.md)
- Ch. 11 — Stream Processing: [stream-processing.md](stream-processing.md)
- Ch. 12 & Practical Stack — The Future of Data Systems: [future-of-data-systems.md](future-of-data-systems.md)
