# Consistency and Consensus (Chapter 9)

Consensus gives distributed nodes the same abstraction that transactions give single-node databases: getting independent nodes to agree on a single truth (e.g., leader identity) without split brain.

## Concept

### Eventual Consistency & Linearizability

- **Eventual consistency**: Merely *convergence* once writes stop—no timing bound; reads prior to convergence can return anything, and bugs emerge only under concurrency or faults. (Distributed consistency deals with replica state under lag/faults, unlike transaction isolation.)
- **Linearizability** (*atomic* / *strong* / *immediate consistency*): Recency guarantee on a **single object** making the system appear as one atomic copy. Once any client reads a newly written value (even observed via an out-of-band channel like Alice phoning Bob about the World Cup final), every subsequent read from any client must return the new value.
- **Single-register flip rule**: Concurrent overlapping reads may return old or new, but once *any* read returns the new value, every subsequent read (even before write ack) must return the new value—the value flips atomically once.

### Where Linearizability Is Required

1. **Locking & leader election**: All nodes must agree on lock owner (`ZooKeeper`, `etcd`—writes are linearizable, **default reads can be stale**; use `etcd` quorum reads or `ZooKeeper.sync()`).
2. **Uniqueness constraints**: Unique usernames, non-negative balances, preventing overselling stock or double-booking seats (foreign keys do not require linearizability).
3. **Cross-channel timing dependencies**: Writing a photo to storage and enqueueing a resize job—if the queue outpaces storage replication, the worker reads stale/missing image data and persists a permanently mismatched thumbnail.

### Ordering, Causality & Total Order Broadcast

- **Causal consistency**: Captures *happens-before* partial order (questions before answers, creates before updates; concurrent branches unordered like Git). Linearizability creates a total order and implies causality, whereas **causal consistency is the strongest consistency model that stays available under partitions and is not slowed by network delay**. Many workloads assumed to need linearizability only need causality.
- **Lamport timestamps**: Pairs `(counter, node_id)`. Nodes/clients carry their max observed counter; recipients jump ahead to `max + 1`. Produces a compact total order consistent with causality, **but** cannot distinguish concurrent from causal operations, and **cannot enforce uniqueness synchronously** (a node cannot tell if another node holds a lower in-flight timestamp without polling everyone, stalling on any failed node).
- **Total order broadcast**: Guarantees (1) reliable delivery (delivered to one -> delivered to all) and (2) identical delivery order across all nodes, fixed at delivery time (an append-only log like `Kafka` or `WAL`). Drives state machine replication, deterministic serializable stored procedures, `ZooKeeper` `zxid` fencing tokens, and atomic username registration (append claim to log, read back until claim appears; first claim wins). **Equivalent problems**: linearizable CAS register, total order broadcast, atomic commit, locks/leases, uniqueness constraints, and consensus.

### Distributed Transactions & Two-Phase Commit (2PC)

- **FLP impossibility**: No deterministic consensus algorithm guarantees progress in a pure asynchronous model if even one node can crash; adding timeouts (even imperfect ones) makes consensus practical.
- **2PC steps**: Acquire global tx ID -> write to participants -> **Prepare** (participants write WAL and reply `"yes"`, **surrendering the right to abort**) -> Coordinator writes `COMMIT` to disk log (**commit point**) -> **Commit** (retry forever until acked).
- **XA (1991)**: C API (not a network protocol). Coordinators often run in-process inside app servers with local disk logs, making stateless apps stateful SPOFs, lacking global deadlock detection or `SSI` support, and amplifying single-node faults into whole-transaction outages. MySQL distributed transactions are reported **`>10×` slower** than single-node transactions (extra `fsync` + network round trips). `3PC` requires bounded network delay—unused in practice.

#### What Happens When the 2PC Coordinator Crashes

| Coordinator Failure Timing | Consequence |
|---|---|
| Before sending `prepare` | Participants safely time out and abort |
| After all `"yes"`, before coordinator log write | Uncommitted; restarts and aborts. Participants remain **in doubt** holding locks until recovery |
| After writing `COMMIT` log, before all commit acks | Undelivered participants stay **in doubt** holding row locks until coordinator recovers (e.g., 20-min outage = 20-min lock hold) |
| Coordinator log permanently lost | Participants stay **in doubt** forever; requires manual intervention or **heuristic decisions** (which may break atomicity) |

### Fault-Tolerant Consensus & Raft

Properties: **Uniform agreement**, **Integrity**, **Validity** (Safety), and **Termination** (Liveness—tolerates `f` node crashes with **`2f + 1` nodes**, e.g., `3` tolerates `1`, `5` tolerates `2`; if majority dies, safety holds and system halts rather than corrupting data).

- **Epochs (`Paxos` ballot, `VSR` view, `Raft` term)**: Solves leader-election circularity. One unique leader per epoch; highest epoch wins; every proposal requires quorum approval; election quorums overlap decision quorums so stale leaders detect newer epochs.
- **Raft step-by-step (supplemental source notes)**: Followers use randomized election timeouts (`150–300 ms`) -> candidate increments `term`, votes for self, sends `RequestVote` (voters grant once per term only if candidate log is at least as up-to-date) -> majority establishes leader sending heartbeats (`AppendEntries`) -> entry commits once majority persists it; partitioned old leader cannot commit and rolls back uncommitted entries upon seeing a higher `term`.
- **ZooKeeper & etcd**: Small in-memory KV stores backed by total order broadcast across `3–5` fixed nodes. Provide linearizable CAS leases, monotonic `zxid`/`revision` tokens, heartbeat sessions with ephemeral lock nodes, and `watch` notifications.

## Trade-offs

### Serializability vs. Linearizability

| Dimension | Serializability | Linearizability |
|---|---|---|
| Scope | Multi-object transactions | Recency of a single object |
| Meaning | Equivalent to *some* serial order (not necessarily real-time) | Reads always see the latest completed write |
| Prevents write skew | Yes | No |

Combining both yields **strict serializability** (`2PL` and serial execution usually qualify; `SSI` intentionally reads snapshots and is **not** linearizable).

### Replication Linearizability & CAP Reframed

| Replication Model | Linearizable? | Notes |
|---|---|---|
| Single-leader | Possibly | Only reading leader or sync follower; breaks on split brain or async failover loss |
| Consensus (`ZooKeeper`, `etcd`) | Yes | Prevents split brain; requires explicit linearizable read (`quorum` / `sync()`) |
| Multi-leader | No | Concurrent writes on multiple leaders conflict |
| Leaderless (`Dynamo`) | Almost never | Clock-based LWW never is; even `n=3, w=3, r=2` (`w+r > n`) fails if Reader B queries stale `{2,3}` after Reader A triggered read `{1,2}`—fixing requires sync read-repair + quorum pre-read on write (still no CAS) |

- **CAP theorem critique**: Partitioning is a fault, not a choice—read CAP as *"linearizable OR available when partitioned"*. Author rejects `"CP"`/`"AP"` labels because CAP ignores latency, defines availability inconsistently, and models only one fault/consistency type.
- **True cost of linearizability is latency, always**: Response time scales at least with network delay uncertainty even with zero faults (even multi-core CPU RAM drops linearizability for speed).

## When to Use

| Requirement | Sufficient Consistency Model | Tools (Source Notes) |
|---|---|---|
| Leader election, distributed locks, cluster config | Linearizable (consensus) | `etcd`, `ZooKeeper`, `Consul` |
| Unique username/email, capacity cap (`1M`-user ticketing) | Single-key linearizable | Single-leader unique constraint, `UPDATE ... SET sold = sold + 1 WHERE sold < capacity`, `DynamoDB` conditional write |
| Comments, replies, social timelines | Causal consistency | Partition by thread/conversation, `MongoDB` causal sessions |
| View counts, likes | Eventual consistency | `Redis INCR`, CRDT counters, async aggregation |
| Global multi-region transactions | Strict serializable | `Spanner`, `CockroachDB` (accepting WAN latency) |
| Cross-system updates (order + payment/event) | Avoid 2PC; use log + idempotence | Outbox + CDC + idempotent consumer, or Saga compensations |

- **Consensus cluster placement**: Deploy an **odd number (`3` or `5`) across AZs in one region**; spanning regions makes every consensus write wait on WAN round trips to the second-nearest region.

## Pitfalls

- **Assuming `ZooKeeper`/`etcd` default reads are linearizable**: Follower reads can serve stale state.
- **Even-sized consensus clusters**: `2` or `4` nodes tolerate zero additional failures over `1` or `3` while shrinking quorum reliability.
- **XA coordinators in ephemeral containers**: Losing local disk logs strands participants in doubt forever.
- **Rolling your own consensus**: Never reimplement Paxos/Raft; keep `ZooKeeper`/`etcd` data small and slow-changing (DNS-cached service discovery does not need consensus).
- **Flaky networks**: Unstable networks cause nonstop leader re-elections and liveness stalls.
- **Checklist**: Odd node count (`3` or `5`) across failure zones; small slow-changing coordination data; distinguish linearizable requirements from causal ones; if using 2PC, durable coordinator logs and an in-doubt recovery runbook are mandatory.
