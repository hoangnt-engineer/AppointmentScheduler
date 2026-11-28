# Consistent Hashing

**Problem & scope**: Distribute data/requests evenly across servers so that adding or removing a server moves very few keys. Foundation of Dynamo, Cassandra, Discord, Akamai, Maglev. Goals: minimal key movement, horizontal scalability, mitigate hotspots (celebrity data not piled on one shard).

## Back-of-envelope
- Rehash problem: `serverIndex = hash(key) % N`. With 4 servers, one dies -> `% 3`: in the source's 8-key example most keys change server, not just server 1's. For a cache this is a cache-miss storm.
- Consistent hashing: only k/n keys move on average (k keys, n slots).
- Virtual nodes: standard deviation of partition size ~10% with 100 vnodes, ~5% with 200 vnodes (cost: metadata memory).
- Supplementary (assumptions, not the book): moving keys when adding node n+1: consistent hashing ~1/(n+1) of keys vs `% N` ~1 - 1/(n+1). Ring metadata for 40 nodes x 200 vnodes = 8,000 tokens ~ 96 KB; lookup by binary search ~13 comparisons.

## High-level design
- Hash space e.g. SHA-1: 0 .. 2^160 - 1, ends joined into a ring.
- Place servers on the ring by hashing name or IP; place keys with the same hash function (no modulo).
- Lookup: from the key's position go clockwise to the first server.
- Add server s4 between key0 and s0: only key0 moves s0 -> s4. Affected range: from s4 counter-clockwise to the previous server (s3).
- Remove s1: only key1 moves to s2.
- Virtual nodes: each physical server appears at many ring positions (s0_0, s0_1, s0_2...); key goes clockwise to the first vnode, mapped back to the physical server. Stronger servers get more vnodes.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Key -> server mapping | `hash % N` vs hash ring | Ring: only k/n keys move on resize; `% N` remaps almost everything. |
| Even distribution | Basic ring vs virtual nodes | Vnodes: basic ring gives unequal partitions (removing s1 doubles s2's range) and clustered servers. |
| Number of vnodes | Few vs many | More = lower deviation (10% at 100, 5% at 200) but more metadata; start ~100-256 per node (supplementary). |
| Heterogeneous servers | Equal vnodes vs weighted | Give powerful servers more vnodes (proportional to capacity). |
| Replica selection | Next N vnodes vs distinct physical nodes | Walk clockwise, skip vnodes of the same physical machine; prefer different AZ/data center. |
| Algorithm alternatives (supplementary) | Rendezvous (HRW), jump consistent hash, Maglev table, fixed hash slots (Redis Cluster 16,384) | Ring + vnodes default; jump hash only for append-only numbered shards; fixed slots for manual control. |
| Ring membership store (supplementary) | etcd / ZooKeeper / gossip / static config | Ring itself needs strong consistency (etcd, CAS on version); gossip like Cassandra/Dynamo trades slower convergence for no central service. |

## Deep dive
- Finding affected keys: when adding a node, the range goes from the new node counter-clockwise to the previous node; those keys move to the new node. When removing, its range goes to the next node clockwise.
- Lookup structure (supplementary): sorted token array `{hash, node_idx}`, `lower_bound(tokens, hash)`, wrap to index 0 at end. Token for vnode v: `hash(node_id + "#" + v)`; vnode count proportional to weight.
- Safe join (supplementary): node states JOINING -> ACTIVE; stream affected hash ranges (rate limited, e.g. 100 MB/s) before serving reads to avoid a miss storm; dual-write to old and new owner meanwhile; stream steps idempotent (newer version wins).
- Ring versioning (supplementary): attach version to requests; nodes reject older versions and return the new ring, so clients with different ring views don't diverge.

## Pitfalls & bottlenecks
- Consistent hashing evens out keys, not load: one hot key still lives on one node. Fix: local cache for a few seconds, replicate hot key to k nodes (`key#1..key#k`), bounded loads.
- Basic ring (no vnodes): uneven partitions and clustering.
- Using language `hashCode()` or unstable hash across clients; use MurmurHash3/xxHash (supplementary).
- Moving read traffic to an empty new node immediately -> miss storm.
- Replicas on the same physical machine/AZ.
- Cache stampede after a node dies: request coalescing (singleflight), TTL jitter.
- Hash flooding when users control keys: use keyed hash (e.g. SipHash with secret seed).

## Interview talking points
- Why `hash % N` is bad on resize (nearly all keys remap -> cache-miss storm).
- Draw the ring; clockwise lookup; compute affected key range on add/remove.
- Why virtual nodes, and their trade-off (memory vs balance); weighted vnodes for heterogeneous servers.
- Name real users: Dynamo, Cassandra, Discord, Akamai, Maglev.
- Follow-ups: how many vnodes? does it solve hot keys (only partially)? why not a key->node lookup table (1B keys too big; only coarse like 16,384 slots)? when is jump hash better than a ring?
