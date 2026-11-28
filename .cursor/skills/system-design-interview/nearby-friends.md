# Nearby Friends (opt-in feature listing friends within range)

## Problem & scope
- Functional: show nearby friends (within 5 miles, configurable, straight-line distance) with distance and last-updated time; list refreshes every few seconds; inactive friends (>10 minutes) disappear; location history is stored (e.g. for ML).
- Non-functional: low latency; reliable but losing an occasional data point is fine; eventual consistency (replica lag of seconds OK). 1B users, 10% use the feature. Privacy (GDPR/CCPA) set aside in the book but must be real in practice.
- Unlike proximity service: places are static, here user locations move constantly. The problem is relaying millions of updates/s to the right people (WebSocket + Redis pub/sub).

## Back-of-envelope
- Refresh every 30 s (walking 3-4 mph, little change in 30 s). 100M DAU use the feature; concurrent = 10% of DAU = 10M. Avg 400 friends, assume all use feature.
- Location update QPS = 10M / 30 ~ 334,000.
- Each update goes to 400 x 10% (online and nearby) = 40 friends -> forwards = 334K x 40 ~ 14M updates/s.
- Pub/sub: memory = 100M channels x ~100 active friends/subscribers x ~20 B = ~200 GB (~2 servers at 100 GB); CPU = 14M pushes/s / 100,000 per server = ~140 servers. Bottleneck is CPU, not memory.
- Location cache: 10M users x <=100 B fits one Redis, but 334K writes/s is too much for one server -> shard.
- Extension (assumptions): location history ~28.9B rows/day, ~1.44 TB/day, ~526 TB/yr; downsample after 30 days. Egress ~11 Gbps.

## High-level design
- P2P is ideal in theory but impractical (flaky mobile connections, battery). Use a shared backend that relays each update to active friends, dropping those beyond the threshold.
- Components:

| Component | Role |
|---|---|
| Load balancer | In front of stateless API servers and stateful WebSocket servers |
| REST API servers (stateless) | Add/remove friends, profile updates (HTTP) |
| WebSocket servers (stateful) | One long-lived connection per client; push friends' locations; initialize client with nearby online friends |
| Redis location cache | Latest location per active user with TTL; each update refreshes TTL; expiry = inactive |
| User DB | Users + friendships (relational or NoSQL), shard by user ID |
| Location history DB | Not used by the feature itself; heavy writes -> Cassandra or sharded RDB by user ID |
| Redis pub/sub | Lightweight message bus; one channel per user; channels are cheap (millions per server) |

- Periodic update flow: client sends location -> LB -> WebSocket server -> in parallel (3) write history DB, (4) update location cache (refresh TTL) + connection handler variable, (5) publish to the user's channel -> (6) pub/sub broadcasts to subscribers (friends' connection handlers) -> (7) each handler computes distance sender-receiver -> (8) within radius: send new location + timestamp to friend's client; else drop.
- WebSocket messages: periodic update (client -> server, no reply), receive update (server -> client), initialize (client sends lat/long/ts, server returns friends' locations), subscribe new friend (returns latest location), unsubscribe.
- Client init: update cache, store in handler variable, load friend list from User DB, batch-read friends' locations from cache (inactive friends have no entry via TTL), compute distances and send those within radius, subscribe to channels of ALL friends (active or not; inactive channels cost only memory), publish own location to own channel.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Architecture | P2P vs shared backend | Shared backend: P2P fails on mobile. Cost: backend relays 14M updates/s |
| Current location store | Durable DB vs Redis with TTL | Redis + TTL: only latest location matters, TTL removes inactive users. If instance dies, replace with empty one; users lose 1-2 update cycles |
| Subscriptions | Only online friends vs all friends | Subscribe to all friends: no online/offline handling; extra memory is not the bottleneck |
| Where to compute distance | Sender vs receiver handler | Receiver's handler (holds its own location in a variable): one calculation per delivery |
| Pub/sub scaling | Single node vs sharded | Shard channels by publisher user ID with consistent hashing (~140 servers by CPU); service discovery (etcd/ZooKeeper, key `/config/pub_sub_ring`) holds the ring; WebSocket servers cache it and subscribe to changes |
| Pub/sub tech | Redis pub/sub vs Erlang | Erlang: ~300 B per process, millions per server, process per user subscribing to friends' processes; but niche, hard to hire |
| Scaling stateful tiers | - | WebSocket node removal: mark draining at LB, wait for connections to close (or long timeout); same for releases |
| Heavy friend counts | - | Hard cap (Facebook 5,000), bidirectional friendship, no celebrity/follower model; subscribers spread across WebSocket servers so no hotspot |

## Deep dive
- Pub/sub is NOT stateless: subscriber lists are state. Moving a channel to another server forces every subscriber to unsubscribe/resubscribe; resizing the ring causes a resubscribe storm and some missed updates. Over-provision for peak, resize rarely and at the lowest-traffic time.
- Resize steps: decide new ring size and provision; update ring key (e.g. `[p_1..p_4]` -> `[p_1..p_6]`); watch dashboard for CPU spike on the WebSocket cluster.
- Replacing a failed server: only its channels move; on-call updates ring (e.g. `p_1` -> `p_1_new`), WebSocket servers tell handlers, each handler compares its channel list to new ring and resubscribes.
- Add/remove friend: app callbacks send subscribe/unsubscribe to WebSocket server; subscribe returns friend's latest location if active. Same callbacks handle toggling location sharing.
- Random nearby strangers (bonus): channels per geohash cell (e.g. `9q8zn6`, `9q8znd`, `9q8znf`, `9q8zn3`); client subscribes to its cell and 8 neighbors.
- Data models: location cache key `user_id` -> `{lat, long, timestamp}`; history `(user_id, latitude, longitude, timestamp)`.
- Extension (not in book): drop out-of-order updates by comparing timestamp; backpressure via conflation (keep only latest location per friend); disabling sharing must take effect immediately (delete cache entry, send `friend_gone`, check flag before publishing); cross-region friends are almost always >5 miles apart, so skip cross-region fan-out except near borders; Cassandra history partitioned `(user_id, day)` with TWCS and TTL.

## Pitfalls & bottlenecks
- Treating pub/sub as stateless / autoscaling it freely.
- Confusing 334K updates/s with 14M pushes/s.
- Polling over HTTP; storing current location in a durable DB and querying by radius.
- No answer for slow clients (buffer growth).
- Reconnect storm after deploy or server loss hits User DB at init step (drain in small batches, jittered reconnect, cache friend lists).
- Dense areas (stadium) in the stranger feature: huge fan-out per cell.
- Trilateration attack and location privacy: round distances, server-side precision reduction, opt-in default off.

## Interview talking points
- Derive 334K QPS and 14M forwards/s; explain why shared backend over P2P.
- Walk the 8-step pub/sub flow and the client init flow.
- Prove pub/sub bottleneck is CPU (~140 servers) not memory (~200 GB).
- Consistent hashing + service discovery for the ring; stateful nodes need draining and rare, off-peak resizing.
- Follow-ups: friends with many friends, strangers nearby (geohash channels), Erlang alternative, why subscribe offline friends, Redis loss tolerance, receiving stale updates after network loss.
