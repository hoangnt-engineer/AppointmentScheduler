# The Trouble with Distributed Systems (Chapter 8)

Distributed cloud systems cannot treat hardware and networks as deterministic. Partial failures, packet delays, skewed clocks, and arbitrary process pauses happen routinely and silently.

## Concept

### Partial Failure

Single computers are built to fail cleanly (crash/kernel panic rather than return wrong answers). HPC supercomputers periodically checkpoint and halt the entire cluster if one node fails. In shared-nothing cloud services, **partial failures** are nondeterministic: some components fail while others keep running, and callers often cannot tell which happened. In clusters of thousands of nodes, something is always failing.

### Unreliable Networks

Asynchronous packet-switched networks give **no guarantee** if or when a packet arrives. When no reply returns, **six causes look identical** to the sender:
1. Request was lost (unplugged cable).
2. Request is queued and will arrive later.
3. Target node crashed.
4. Target node is paused (e.g., GC) and will resume later.
5. Response was lost.
6. Response was delayed.

- **Real-world faults**: Medium-sized DC study logged ~`12` network faults/month (half single-machine, half full-rack); switch config errors beat hardware redundancy; switch upgrades delayed packets >1 min; sharks bit undersea cables; faulty NICs dropped outbound packets while receiving normally (one-way partitions).
- **Failure detection**: OS `RST`/`FIN` only signals process death if the OS is alive; **TCP ack proves packet delivery, NOT application processing**—require application-level confirmations.
- **Queuing delays**: Caused by switch port buffers (packet drops + TCP retransmits), OS CPU queues, hypervisor VM steal time, TCP flow control, and multi-tenant noisy neighbors (e.g., MapReduce saturating shared links). Near-capacity systems suffer rapid queue growth. Packet switching trades bounded delay (available in circuit-switched networks like ISDN: `16 bits / 250 µs`) for dynamic burst utilization; unbounded delay is a cost trade-off, not a law of physics. `UDP` omits flow control/retries for predictable latency in VoIP/video.

### Unreliable Clocks

Each node has a quartz oscillator synced via NTP, exhibiting drift (Google assumes `200 ppm`: up to `6 ms` error every `30 s`, or `17 s` per day). Firewall-blocked NTP fails silently; internet NTP has `>= 35 ms` error (spikes to ~`1 s`); some NTP servers drift by hours; leap seconds crash software (mitigate via **smearing** over a full day); VM suspension causes sudden clock jumps; high-frequency trading (`MiFID II` `< 100 µs` UTC accuracy) requires GPS + PTP.

| Property | Time-of-Day Clock | Monotonic Clock |
|---|---|---|
| APIs | `System.currentTimeMillis()`, `CLOCK_REALTIME`, `Date.now()` | `System.nanoTime()`, `CLOCK_MONOTONIC`, `performance.now()` |
| Meaning | Seconds since 1970 UTC epoch | Arbitrary reference (e.g., boot time) |
| Behavior | **Can jump backward** on NTP sync | Always moves forward (NTP only slews rate <= `0.05%`) |
| Cross-node comparison | Meaningful only within sync error bounds | Meaningless across nodes |
| Use for | User-facing timestamps | Timeouts, elapsed latency measurement |

- **LWW Clock-Skew Data Loss**: With only `3 ms` clock skew, a causally later write stamped `42.003 s` is silently overwritten by an earlier write stamped `42.004 s`. Slower-clock nodes cannot overwrite faster-clock nodes until skew disappears. LWW cannot separate causal from concurrent writes—use logical counters or version vectors instead.
- **Confidence intervals & Google Spanner TrueTime**: Clocks actually know `[earliest, latest]`. Spanner's GPS + atomic clocks keep uncertainty around **~7 ms** and perform a **commit wait** across the interval width so non-overlapping transactions preserve causal ordering globally.

### Process Pauses

A node can be frozen mid-function—even right after checking `lease.isValid()`—and wake up long after its lease expired and another leader took over. Causes: stop-the-world GC (up to minutes), VM suspend / live migration, laptop sleep, hypervisor CPU steal, synchronous disk or network-attached (`EBS`) I/O, JVM class loading, memory swapping, accidental `SIGSTOP` (`Ctrl-Z`). Mitigation: treat GC as planned maintenance (drain traffic, GC, resume) or use periodic process restarts with small short-lived heaps.

### Majority Truth, Leases, and Fencing Tokens

A node cannot trust its own local time or health (e.g., one-way link drop or 1-minute GC pause). Decisions require a **majority quorum** (`3` nodes tolerate `1` failure; `5` tolerate `2`).

- **Fencing tokens**: Every lock/lease grant returns a monotonically increasing number (`zxid`/`cversion` in ZooKeeper, `revision` in etcd). Every write sends this token, and **the storage server itself rejects tokens lower than the highest seen** (client-side checks fail under pauses). Optimistic locking (`UPDATE ... WHERE version = ?`) is a storage-enforced fencing token.

### Byzantine Faults & System Models

- **Byzantine faults**: Nodes actively lie or forge messages. Relevant for aerospace radiation or untrusted multi-party networks (`> 2/3` honest nodes required; useless if all nodes share the same software bug). Unneeded inside a single organization's data center, though defend against accidental corruption with app-layer checksums, input validation, and multiple NTP servers.
- **Timing models**: Synchronous (bounded delay/pause/drift—unrealistic), **Partially synchronous** (usually synchronous, occasionally unbounded—realistic), Asynchronous (no clock/delay bounds).
- **Fault models**: Crash-stop, **Crash-recovery** (restarts with disk intact, RAM lost—realistic), Byzantine.
- **Safety vs. Liveness**: **Safety** ("nothing bad happens", e.g., fencing token uniqueness; once broken, cannot be undone; must hold under all network/node faults) vs. **Liveness** ("something good eventually happens", e.g., availability/eventual consistency; allowed to depend on majority survival and eventual network recovery). Watch out for **limping nodes** (1 Gb NIC degraded to 1 Kb/s).

## Trade-offs

- **Short vs. long timeouts**: Too short triggers false failovers, duplicate work (sending emails twice), and cascading overload; too long delays failure recovery. Measure real RTT distributions and use adaptive detectors like **Phi Accrual** (`Akka`, `Cassandra`).
- **Real-time guarantees**: Hard real-time RTOS eliminates unbounded pauses at massive cost and lower throughput; server software must assume arbitrary pauses instead.

## When to Use

| Uncertainty | Avoid | Do This Instead |
|---|---|---|
| No response from remote node | Treating timeout as definite failure | Make operations idempotent, retry with backoff, provide status lookup |
| Detecting failed nodes | Aggressive fixed short timeouts | Measure RTT distributions; use adaptive timeouts (`Phi Accrual`) |
| Measuring elapsed durations | `Date.now()`, `System.currentTimeMillis()` | Use monotonic clocks (`performance.now()`, `System.nanoTime()`) |
| Ordering events across machines | Comparing wall-clock timestamps | Use sequence numbers, single-leader log, Lamport timestamps, or version vectors |
| Distributed locks | Assuming lease validity after local check | Enforce monotonic fencing tokens at the storage resource |
| Cluster-wide decisions | Single-node unilateral judgment | Majority quorum |

### Product Mapping (Source Notes)

- **Time sync**: `chrony`, `NTP`, `Amazon Time Sync Service` (monitor clock skew as a metric).
- **Failure detection**: `Phi Accrual` (`Cassandra`, `Akka`); tune Kubernetes liveness/readiness probes to avoid restart cascades on temporary slowdowns.
- **Distributed locks**: `etcd` leases, `ZooKeeper` ephemeral nodes (`zxid`). **Redis locks (including Redlock) do not issue storage-checked fencing tokens** (Kleppmann's published critique).
- **Resilience**: AWS SDK jittered retries; `resilience4j`, `Polly`, `cockatiel` for timeouts, retries, circuit breakers.

## Pitfalls

- **Silent corruption via clock skew**: Bad clocks do not crash nodes—they silently drop writes and corrupt data.
- **GC-induced dual writers**: Old leader freezes on GC, failover promotes new leader, old leader resumes and writes without fencing.
- **Retry storms**: Immediate unthrottled retries overwhelm a degraded downstream service.
- **Naive lease code**: Checking `expiry - currentTimeMillis() < 10000` mixes external expiry timestamps with unsynced local wall clocks and remains vulnerable to pauses right before `process()`.
- **Checklist**: Every network/DB call has timeouts; retries are bounded, transient-only, jittered exponential backoff; all retryable write APIs carry idempotency keys; no wall-clock conflict resolution on critical data; distributed locks pair with storage-checked fencing tokens/versions; fault-test with injected network delays and `SIGSTOP` pauses.
