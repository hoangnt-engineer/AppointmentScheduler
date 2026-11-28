# Digital Wallet (Ch28)

## Problem & scope
- Transfer balance between two wallets at **1,000,000 TPS**; availability 99.99%; transaction guarantee; **reproducibility** (rebuild any historical balance by replaying data from the start; reconciliation only shows *that* data mismatches, not *why*). No FX.
- Chapter is an evolution chain; each step fixes the weakness of the previous one.

## Back-of-envelope
- Assume 1,000 TPS per relational DB node. 1M TPS -> 1,000 nodes; each transfer = 2 operations (debit + credit) -> 2M ops/s -> **2,000 nodes**.
| TPS per node | Nodes (2M ops/s) |
|---|---|
| 100 | 20,000 |
| 1,000 | 2,000 |
| 10,000 | 200 |
- Goal: raise TPS per node to cut hardware cost.

## High-level design (final)
```
Client -> Reverse proxy -> Saga/TCC coordinator (phase status table)
   -> Raft node groups (partitions by hash(account)); each group:
      leader: command list -> validate -> event list (mmap file) -> Raft replicate
      state machine + RocksDB state + snapshots (HDFS/object store)
   Event queue -> read-only state machines (CQRS) -> push state back via reverse proxy
```
- API: `POST /v1/wallet/balance_transfer {from_account, to_account, amount (string), currency, transaction_id (uuid, dedup key)}`.

## Key decisions & trade-offs (the 7-step evolution)
| Stage | Gain | Loss |
|---|---|---|
| 1. Redis shards (`hash(accountID) % partitions`, Zookeeper holds partition config, stateless wallet service) | Fast | Not durable; two updates not atomic (crash after debit = money lost) |
| 2. Transactional DBs + 2PC / TC/C / Saga | Atomic | Hard to audit |
| 3. Event sourcing with external DB + Kafka | Auditable | Slow (many network hops) |
| 4. File-based event sourcing (mmap, RocksDB, snapshots) | Fast | One node is a single point of failure |
| 5. Raft replicates the event list | Reliable | One group cannot carry 1M TPS |
| 6. CQRS + reverse proxy + push | Synchronous feel for user | More components |
| 7. Sharded Raft groups coordinated by TC/C or Saga | Scales | Must tolerate intermediate states + compensation logic |

| Decision | Options | Choice & why |
|---|---|---|
| Distributed txn protocol | 2PC, TC/C, Saga | 2PC: DB-level (XA), holds locks (slow), coordinator is SPOF, needs DB support. TC/C and Saga: app-level, DB-agnostic, undo logic in app. Chosen for wallet: **Saga orchestration** |
| TC/C vs Saga | | Same compensating-logic location (app); TC/C order arbitrary + parallel; Saga linear, no parallel. Latency-insensitive/few services: either (Saga is microservice trend). Latency-sensitive/many services: TC/C |
| Saga style | choreography vs orchestration | Orchestration (single coordinator); choreography needs per-service state machines, hard with many services |
| What to replicate | command, event, state, snapshot | Only the **event list** (commands non-deterministic: randomness/I/O; state & snapshot rebuilt by replay) |
| Replication | Raft | Majority alive: 5 nodes tolerate 2 failures, 3 tolerate 1; leader/candidate/follower, max one leader |
| Getting results | pull, pull via reverse proxy, push | Push: read-only state machine pushes to reverse proxy when event arrives; makes async look sync to user |

## Deep dive
**TC/C** (each phase is a separate **local transaction**; in 2PC both phases live in one txn). Transfer $1 A->C:
| Phase | A | C |
|---|---|---|
| Try | debit $1 | NOP |
| Confirm | NOP | credit $1 |
| Cancel | credit $1 back | NOP |
- Valid Try order: **debit first, credit later** (credit-first: C's money may be withdrawn before Cancel; both concurrently: messy).
- **Out-of-order**: Cancel arrives at C before Try -> record flag "Cancel seen, Try not seen"; late Try checks flag and fails.
- **Phase status table** (in the debited account's DB): txn id + content, Try status per DB (not sent / sent / response received), phase 2 name (Confirm/Cancel) and status, out-of-order flag. Lets a restarted coordinator resume.
- Intermediate state is **unbalanced** (after Try, A+C = $0 vs $1 before); visible because app-level.

**Saga**: linear local transactions; on failure roll back in reverse with compensating txns (n ops -> prepare 2n). Debit before credit.

**Event sourcing**: command (intent, FIFO queue, may be invalid/non-deterministic) -> event (validated, past-tense, deterministic result; one command -> 0..n events; e.g. A:-$1, C:+$1) -> state (balance map). State machine must be **deterministic** (no randomness/I/O). Five steps: read command, read balance, validate + emit events, read next event, apply event to DB.
- Audit answers: balance at any time = replay events to that time; correctness = recompute from events; logic after code change = run different code versions on the same events and compare.
- **CQRS**: publish events, not state; one write state machine, many read-only ones (eventually consistent, lag then catch up).

**High-performance**: command/event lists as local files (sequential append is fast; cache recent in memory); **mmap** (disk write + memory cache together); state in **RocksDB** (LSM tree, write-optimized) or SQLite; **snapshots** (e.g. at 00:00, immutable binary files in object store like HDFS) so read-only machines load a snapshot instead of replaying from event 0.

**Raft failure handling**: leader dies -> new leader elected; if it died before a command became an event, client times out and resends to new leader. Follower dies -> retry forever until it restarts or is replaced.

**Distributed saga happy path (15 steps)**: user -> coordinator writes phase status -> sends "A debit $1" to Partition 1 -> leader stores command, validates, makes event, Raft replicates -> CQRS read path rebuilds state -> push success to coordinator -> coordinator records P1 success -> sends "C credit $1" to Partition 2 -> same -> records P2 success -> returns result.

## Pitfalls & bottlenecks
- Redis as source of truth for balances; credit-before-debit; 2PC across hundreds of DBs at 1M TPS.
- State machine doing I/O or randomness breaks determinism; editing old events when business rules change.
- Raft group alone is limited; each stateful node is a SPOF until replicated.
- (Source's extension) With ~200 partitions nearly every transfer is cross-partition, so the coordinator (several status writes/transfer) becomes the next bottleneck and must itself be sharded and durable. Hot accounts: credits are commutative, split into sub-accounts.

## Interview talking points
- Derive 2,000 nodes (1M TPS x 2 ops / 1,000 per node); lever is TPS per node.
- Why Redis shard fails (non-atomic) and 2PC's downsides.
- TC/C: each phase a local txn, debit first, Cancel-before-Try flag; compare TC/C vs Saga by latency and service count.
- Event sourcing (command/event/state/deterministic state machine) answers audit questions; only the event list needs protection (Raft).
- Narrate the 7-step evolution and why each step exists.
