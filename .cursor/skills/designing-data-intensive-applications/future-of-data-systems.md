# The Future of Data Systems & Practical Stack (Chapter 12 + Practical Notes)

Chapter 12 synthesizes DDIA into a cohesive architecture: a single authoritative write ordering, derived views maintained asynchronously via logs, end-to-end correctness checks, and ethical data stewardship.

## Concept

### Data Integration & Unbundling the Database

No single storage engine serves OLTP, full-text search, warehouses, caches, and ML models well. Route every write through **one total-ordering system** (source-of-truth DB + CDC, or event log) and derive all other views deterministically and idempotently.

- **Limits of total order**: Breaks when throughput exceeds one node (partitioning), multi-DC leaders, independent microservices, or offline clients (e.g., user unfriends someone then sends a rude message across separate services; notification service may deliver the message before processing the unfriend).
- **Reprocessing & Lambda architecture**: Replaying logs builds parallel new views safely and reversibly (like laying a third gauge rail). **Lambda architecture** (fast approximate stream + slow accurate batch) forces duplicating logic across two frameworks, complicates joins/sessions, and degrades batch into incremental streaming. Replace with one replayable stream engine supporting event time and effectively-once (`Apache Beam` on `Flink` or `Dataflow`).
- **Unbundling**: Database internals (`CREATE INDEX` snapshot + catch-up + updates, materialized views, replication logs) mirror org-wide CDC/log dataflows. Separate stateless compute (Kubernetes) from stateful DBs, and subscribe to reference streams (e.g., exchange rates cached locally via stream–table join) rather than synchronous cross-service RPCs (*"the fastest and most reliable network request is no network request at all"*).
- **Write path vs. read path**: Derived views shift work along the write-to-read boundary; pushing updates via WebSockets extends the write path to the client screen; logging read requests records what users observed before acting.

### End-to-End Correctness (Saltzer, Reed, Clark 1984)

Low-level mechanisms (TCP deduplication, 2PC) cannot stop user double-submissions after browser timeouts. **End-to-end argument**: correctness requires participation from both application endpoints—generate a unique `request_id` (`Idempotency-Key`) on the client and enforce uniqueness at the final database:

```sql
ALTER TABLE requests ADD UNIQUE (request_id);
BEGIN TRANSACTION;
INSERT INTO requests (request_id, from_account, to_account, amount)
  VALUES ('0286FDB8-D7E1-423F-B40B-792B3608036C', 4321, 1234, 11.00);
UPDATE accounts SET balance = balance + 11.00 WHERE account_id = 1234;
UPDATE accounts SET balance = balance - 11.00 WHERE account_id = 4321;
COMMIT;
```

Database `UNIQUE` constraints uphold integrity even under weak isolation, unlike application-level check-then-insert.

- **Partitioned uniqueness & transfers without 2PC**: Route registration claims by `hash(username)` to a single-threaded stream processor with local state (first wins). For cross-account transfers: append request to a log partitioned by `request_id` -> deterministic processor emits debit (`acct A` partition) + credit (`acct B` partition) events carrying `request_id` -> downstream processors deduplicate by `request_id` (plus an upstream payer-partition balance check if overdrafts must be rejected).

### Timeliness, Integrity & Trust-but-Verify

- **Timeliness vs. Integrity**: Stale reads (timeliness) heal automatically; lost, corrupted, or contradictory state (integrity) is permanent. Dataflow architectures separate them—achieving strong integrity without global coordination via atomic log appends, deterministic derivation, and end-to-end request IDs.
- **Relaxed constraints & apologies**: Compensating business workflows (re-seating double-booked customers, airline overbooking, offline ATM withdrawal limits with overdraft fees, **Saga** compensations across external travel/hotel vendors) are often cheaper than global coordination—reserve synchronous checks for irreversible actions.
- **Auditing**: Hardware bit flips, rowhammer, silent disk corruption, TCP checksum escapes, and rare DB bugs (MySQL unique violations, PG SSI edge cases) happen. Continuously audit: scrub replica checksums (`HDFS`, `S3`), reconcile row counts/sums between source and derived stores, enforce message-in == message-out invariants, and test backup restores regularly.

### Ethics & Privacy

Predictive ML models can create **algorithmic prisons** with zero appeals, launder bias through proxy attributes (ZIP codes, IP addresses), judge individuals by *"people like you"* rather than accountable behavior, and reinforce poverty feedback loops. Treat personal data as a **toxic asset** (subject to breaches, subpoenas, bankruptcy sale): minimize retention, delete when unneeded, and encrypt end-to-end.

## Trade-offs

| Dimension | Distributed Transactions (`2PC` / `XA`) | Log-Derived Data |
|---|---|---|
| Ordering | Locks (`2PL`) | Single log / partition |
| Effectively-once | Atomic commit | Deterministic retry + idempotency |
| Guarantees | Typically linearizable + read-your-writes | Asynchronous; no timeliness guarantee |
| Failure behavior | One failed node aborts all (amplifies faults) | Asynchronous isolation localizes faults |

| Dimension | Federated Database | Unbundled Database |
|---|---|---|
| Integration point | Read side (unified query layer, e.g., PostgreSQL FDW) | Write side (CDC + event log keeping stores synced) |
| Tradition | Relational | Unix small composable tools |

## When to Use

- **Keep it simple**: If one relational database handles your workload (including basic search and `JSONB`), do **not** add distributed complexity.
- **Add specialized engines**: Only when advanced search, analytics, or multi-team distribution warrants it, synced via **Outbox** or **CDC**.

### Practical Stack Recipes (`PostgreSQL`, `Kafka`, `SQS`, `Prisma` — Source Notes)

**1. Transactional Outbox in PostgreSQL**:
```sql
CREATE TABLE outbox (
  id uuid PRIMARY KEY,
  aggregate_id text NOT NULL, -- Kafka message key
  type text NOT NULL,
  payload jsonb NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

BEGIN;
UPDATE orders SET status = 'PAID' WHERE id = $1 AND status = 'PENDING';
INSERT INTO outbox (id, aggregate_id, type, payload)
VALUES (gen_random_uuid(), $1, 'OrderPaid', $2);
COMMIT;
```
Relay or `Debezium` Outbox Event Router publishes with `key = aggregate_id` to preserve per-entity partition order.

**2. Idempotent Consumer in PostgreSQL + Prisma**:
```sql
CREATE TABLE processed_events (
  consumer text NOT NULL,
  event_id uuid NOT NULL,
  PRIMARY KEY (consumer, event_id)
);
```
```typescript
await prisma.$transaction(async (tx) => {
  const inserted = await tx.$executeRaw`
    INSERT INTO processed_events (consumer, event_id) VALUES ('billing', ${event.id}::uuid)
    ON CONFLICT DO NOTHING`;
  if (inserted === 0) return;
  await tx.invoice.create({ data: toInvoice(event) });
});
// Commit Kafka offset or delete SQS message only after tx commits
```
Alternative when entities have monotonic versions: `UPDATE ... SET data = :new, version = :v WHERE id = :id AND version < :v`.

**3. Key Selection & Read Replicas**:
- Keys: `order_id` (orders), `user_id` (users), `store_id` salted for massive stores, `MessageGroupId = entity_id` (SQS FIFO), round-robin (unordered logs/metrics).
- Read replicas: Separate primary (`Prisma` write + read-your-writes flows) vs. replica client (reports/lists); monitor lag and fall back to primary if lag exceeds threshold.
- Event evolution: JSON Schema / shared TS types (optional additions, ignore unknown fields) or Avro/Protobuf + registry; tag events with `type` + `version`, publish new event types rather than mutating old meanings.

### Post-2017 Ecosystem Updates (Noted in Source)

- `Kafka` added transactions, idempotent producers, and ZooKeeper-free `KRaft` mode (`3.x+`).
- `MySQL 8.0.16+` enforces `CHECK` constraints; `MySQL 8` supports `SKIP LOCKED`.
- `PostgreSQL 12+` no longer treats CTEs as optimization fences by default; `PostgreSQL 10+` added `IDENTITY` columns.
- `Hadoop MapReduce` has largely given way to `Spark`, `Flink`, and cloud data warehouses.

## Pitfalls

- **Assuming TCP or 2PC solves user retries**: Browser timeouts generate fresh HTTP requests—require client `Idempotency-Key` + DB `UNIQUE` constraint.
- **Unnecessary unbundling**: Introducing Kafka/microservices/CDC when a single PostgreSQL instance suffices creates pure accidental complexity.
- **Missing reconciliation**: Never trusting silent storage/bug perfection—reconcile source-of-truth vs. derived totals and test restores regularly.
- **Correctness checklist**: Client-generated unique IDs on all mutations; clear source-of-truth ownership per domain; replayable derived views; scheduled cross-store reconciliation jobs; recent tested backup restores; explicit personal-data retention/deletion policies.
