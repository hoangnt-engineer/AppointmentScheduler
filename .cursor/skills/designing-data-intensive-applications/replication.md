# Replication (Chapter 5)

Static data is easy to copy; replication complexity comes entirely from handling concurrent changes across replicas.

## Concept

### Single-Leader Replication

- One replica is the **leader** (accepts writes); **followers** apply changes from the leader's replication log in exact order. Reads go to leader or followers (`PostgreSQL`, `MySQL`, `Oracle Data Guard`, `SQL Server AlwaysOn`, `MongoDB`, `Kafka`, `RabbitMQ`).
- **Sync vs. Semi-sync vs. Async**: Semi-synchronous keeps 1 synchronous follower (promoted/replaced if slow) and the rest asynchronous, guaranteeing writes reside on at least 2 nodes. Normal replication lag is sub-second, with no upper bound (can hit minutes).
- **Adding followers without downtime**: Take a consistent snapshot anchored to an exact log coordinate (`LSN` in PostgreSQL, `binlog coordinates` in MySQL), copy snapshot, replay backlog since that position.
- **Node recovery & failover**: Follower restart catches up from its last processed log position. Leader failover requires: (1) timeout detection (e.g., 30 s), (2) electing the most up-to-date follower (consensus, see [consistency-and-consensus.md](consistency-and-consensus.md)), (3) reconfiguring clients and demoting any returning old leader.

#### Four Replication Log Formats

| Log Mechanism | How It Works | Issues |
|---|---|---|
| Statement-based | Ships `INSERT`/`UPDATE`/`DELETE` SQL to followers | Breaks on non-deterministic functions (`NOW()`, `RAND()`), auto-increment, triggers (`MySQL <5.1` switched to row-based when needed) |
| WAL shipping | Ships raw storage-engine WAL bytes (`PostgreSQL`, `Oracle`) | Tightly coupled to storage engine bytes; leader and followers generally cannot run mixed versions (requires downtime upgrades) |
| Logical (row-based) | Dedicated row log: inserted column values, deleted PK, updated PK + new values (`MySQL` row binlog) | Decoupled from storage layout, backward compatible, easily consumed by external systems (**CDC foundation**) |
| Trigger-based | App-level triggers log changes into a table for external replication | Flexible (partial/cross-engine replication), high overhead and brittle |

### Three Replication Lag Anomalies

| Anomaly | Failure Scenario | Mitigations |
|---|---|---|
| **Read-your-writes** | User submits comment to leader, reloads page hitting lagging follower, comment "disappears" | Read user's own mutable data from leader; read from leader for `1 min` after write (or skip followers >`1 min` behind); client tracks write timestamp/`LSN` and routes to a caught-up replica; cross-device requires centralized metadata + same-DC routing |
| **Monotonic reads** | User reads Follower 1 (fresh, sees comment), then reloads hitting Follower 2 (stale, comment gone—time moves backward) | Pin each user to a consistent replica via `hash(user_id)` (guarantee breaks if pinned replica fails) |
| **Consistent prefix reads** | Answer routes through low-lag partition and arrives before question on high-lag partition | Write causally related records to the same partition, or explicitly track causal dependencies |

### Multi-Leader Replication

Multiple nodes accept writes and replicate asynchronously to each other. Rarely justified within one data center; valid for: (1) **multi-datacenter** (local low-latency writes, DC outage tolerance, WAN resilience), (2) **offline-capable clients** (`CouchDB`), and (3) **collaborative editing**.

- **Write conflict handling**:
  - **Conflict avoidance (preferred)**: Route all writes for a given record through a single "home" DC leader (breaks on DC failover).
  - **Last Write Wins (LWW)**: Higher ID/timestamp wins—**silently loses writes**.
  - **Custom merge**: On write (background handler) or on read (return all conflicting versions like `CouchDB` siblings).
  - **Automatic structures**: CRDTs, Git-style mergeable structures, operational transformation.

### Leaderless Replication (Dynamo-Style)

Clients write and read directly across `n` replicas (`Riak`, `Cassandra`, `Voldemort`; **note**: `AWS DynamoDB` is single-leader per partition, not leaderless). No failover needed—dead nodes are simply skipped.

- **Catch-up mechanisms**: **Read repair** (client sees stale version on replica 3 vs. replicas 1 & 2, writes back newer version—works only for frequently read keys) + **Anti-entropy** (background comparison copying missing data; cold data loses durability without it).
- **Quorums (`w + r > n`)**: Send requests to all `n` nodes in parallel; wait for `w` write acks and `r` read responses. Because `w + r > n`, write and read sets overlap by at least one node.
- **Sloppy quorum & hinted handoff**: During a network partition, write temporarily to reachable non-home nodes (keeping a hint), then hand writes back when home nodes recover (`Riak` on by default; `Cassandra`/`Voldemort` off). Preserves write availability, **not** fresh reads.
- **Detecting concurrent writes (*happens-before*)**: Server increments version on write; reads return all un-overwritten values + version; writes attach the read version and merge received values; server overwrites versions `<=` sent version and retains higher/concurrent **siblings**. Merging via set union resurrects deleted items—must use **tombstones** or **CRDTs**. Across multiple replicas, per-replica counters form a **version vector** (`Riak` causal context).

## Trade-offs

### Sync vs. Async Single-Leader

| Aspect | Synchronous | Asynchronous |
|---|---|---|
| Leader action | Blocks until follower confirms | Responds immediately after sending |
| Durability | Follower guaranteed up-to-date; zero data loss on leader crash | Leader crash loses acknowledged un-replicated writes |
| Availability | One slow/dead follower stalls all writes | Leader accepts writes even when all followers lag |

### Quorum Configurations (`w + r > n`)

| Config | `w + r` vs. `n` | Tolerated Node Outages | Behavior |
|---|---|---|---|
| `n=3, w=2, r=2` | `4 > 3` | `1` node | Most common balanced default (`w = r = ceil((n+1)/2)`) |
| `n=5, w=3, r=3` | `6 > 5` | `2` nodes | Higher fault tolerance |
| `n=3, w=3, r=1` | `4 > 3` | Reads: `2`; Writes: `0` | Very fast reads, any dead node blocks all writes |
| `n=3, w=1, r=1` | `2 <= 3` | `2` nodes | Fast and highly available, high risk of stale reads |

**Why `w + r > n` is still NOT a hard guarantee**: Sloppy quorums break overlap; concurrent writes lack order (LWW drops data via clock skew); reads overlapping in-flight writes see old or new nondeterministically; failed writes (`< w` acks) do not roll back; restoring a failed node from a stale replica drops fresh copies below `w`; no read-your-writes, monotonic reads, or consistent prefix; even `n=3, w=3, r=2` can fail linearizability (see [consistency-and-consensus.md](consistency-and-consensus.md)).

## When to Use

| Requirement | Topology | Trade-off |
|---|---|---|
| Single region, transactions, clear consistency | Single-leader, semi-synchronous | Writes bottleneck on one leader; failover risks |
| Heavy read scaling | Single-leader + read replicas | Must solve read-your-writes explicitly |
| Multi-continent users needing low local write latency | Multi-leader (one per region) | Write conflicts; pin records to a "home" region when possible |
| Offline devices, real-time collaboration | Multi-leader + CRDTs | Complex merge semantics |
| High write volume tolerating eventual consistency | Leaderless, quorum | No read-your-writes; LWW loses concurrent writes |

### Product Mapping & Settings (Source Notes)

| Product | Replication Model | Key Settings |
|---|---|---|
| `PostgreSQL` | Single-leader (`WAL` streaming / logical) | `synchronous_commit`, `synchronous_standby_names` |
| `MySQL` | Single-leader (`row` binlog) | Semi-sync plugin, `GTID` for failover |
| `Aurora` | Single writer, storage replicated `6×` across `3 AZs` (`4/6` write quorum) | Reader endpoint for read replicas |
| `MongoDB` | Replica set (single primary) | `writeConcern: majority`, `readConcern`, causal consistency sessions |
| `Cassandra` | Leaderless | `ONE`, `QUORUM`, `LOCAL_QUORUM`; LWW is the only built-in resolution |
| `DynamoDB` | Single leader per partition (`3` replicas) | Eventually consistent reads default; optional strongly consistent; Global Tables = multi-region LWW |
| `Redis` | Single-leader async | Failover can drop writes; `WAIT` blocks for replicas |
| `Kafka` | Single leader per partition | `acks=all` + `min.insync.replicas=2` with replication factor `3` |

## Pitfalls

- **Async failover data loss & external state drift**: Discarded writes stay in caches/search indexes. In the **GitHub MySQL incident**, promoting a lagging follower reused auto-increment PKs that still mapped to other users' cached data in `Redis`, leaking private data.
- **Split brain & hasty timeouts**: Two leaders accepting writes simultaneously corrupts data (poorly designed STONITH fencing can shoot both nodes); short timeouts trigger cascading failovers under load spikes—many teams prefer manual failover.
- **Multi-leader conflict traps**: Amazon's shopping cart union-merge kept additions without deletions, resurrecting removed items; cross-field invariants (two leaders booking the same room at the same time) conflict invisibly; all-to-all topologies let `UPDATE` overtake `INSERT` unless ordered by version vectors; auto-increment IDs collide across DCs (use UUIDs or disjoint ranges).
- **LWW in Cassandra**: Silently discards acknowledged concurrent writes; safe only for immutable UUID-keyed records or dispensable caches.
- **Checklist**: Monitor replication lag (seconds and bytes, e.g., `pg_current_wal_lsn()` vs. `pg_last_wal_replay_lsn()`); isolate flows needing leader reads; drill failover and measure RPO/RTO; enforce fencing on old leaders; avoid node-local auto-increment IDs in multi-leader setups.
