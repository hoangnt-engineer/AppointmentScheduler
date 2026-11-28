# Rate Limiter

**Problem & scope**: Server-side limiter for APIs. Limit requests per client in a time window, reject extras with HTTP 429. Flexible rules (by IP, user ID, endpoint), large scale, distributed environment, tell the user when throttled.
Non-functional: accurate, low latency (must not slow HTTP responses), low memory, shared across servers, highly fault tolerant (cache failure must not take the system down).
Benefits: blocks DoS (intentional or not), cuts cost (paid third-party API calls), stops bot overload. Examples: Twitter 300 tweets/3 h; Google Docs API 300 reads/60 s per user.

## Back-of-envelope
- Source gives no numbers for this chapter. Buckets needed: one per endpoint per user (e.g. 1 post/s, 150 friend requests/day, 5 likes/s = 3 buckets per user); one per IP if limiting by IP; one global bucket for system-wide limits (e.g. 10,000 req/s).
- Cloudflare: 194 edge servers (5/2020); sliding window counter wrongly allowed/blocked only 0.003% of 400M requests.
- Supplementary (not from the book; assumptions): 100M DAU x 50 req = ~58K avg QPS, ~290K peak; token bucket key ~120 B; sliding log up to ~50x more memory per key; Lua script ~80K cmds/s per Redis shard.

## High-level design
- Placement: client (untrusted, forgeable) < server API / middleware before API servers < API gateway (often already has rate limit + SSL termination, auth, IP whitelist).
- Flow: Client -> rate limiter middleware -> (allowed) API servers / (blocked) 429 back to client, optionally into a queue for later processing (e.g. orders).
- Counters in Redis (in-memory; DB too slow): `INCR` bumps counter, `EXPIRE` sets TTL.
- Rules on disk -> workers -> rules cache -> middleware.
- Rule config (Lyft style): `domain`, `descriptors` with `key`/`value`, `rate_limit: { unit: day, requests_per_unit: 5 }`.
- Blocked response: HTTP 429 + headers `X-Ratelimit-Remaining`, `X-Ratelimit-Limit`, `X-Ratelimit-Retry-After`.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Where to place | Client / API server / middleware / API gateway | Gateway if already present; self-build server-side if you need a specific algorithm; commercial gateway if short on staff. Client is untrusted. |
| Algorithm | Token bucket, leaking bucket, fixed window, sliding window log, sliding window counter | Token bucket as default (burst-friendly, low memory, flash sale); leaking bucket for steady outflow; sliding counter for large scale smoothing. |
| Counter store | DB vs Redis | Redis: in-memory, fast, INCR/EXPIRE, sorted sets. |
| Race condition fix | Locks / Lua script / Redis sorted set | Lua script (atomic in Redis) or sorted set; locks work but are slow. |
| Multi-limiter sync | Sticky sessions vs centralized store | Centralized Redis shared by all limiters; sticky sessions do not scale or flex. |
| Blocked requests | Drop vs queue | Drop with 429, or enqueue for later (e.g. orders). |
| Multi-DC | Central vs per-edge | Edge servers near users; sync across DCs with eventual consistency. |

## Deep dive
| Algorithm | Burst | Memory | Accuracy | Best for |
|---|---|---|---|---|
| Token bucket (Amazon, Stripe) | Allowed | Low | Good | Default, flash sale |
| Leaking bucket (Shopify) | Smoothed (FIFO queue, fixed drain rate) | Low | Good | Stable processing rate |
| Fixed window | Edge-of-window spike | Very low | Poor at edges | Per-minute/day quotas |
| Sliding window log | None | High | Exact | Strict limits, low traffic |
| Sliding window counter | Smoothed | Low | Approximate | Large scale |

- Token bucket: params = bucket size + refill rate. Example bucket 4, refill 4/min: 1 req leaves 3; 3 reqs leave 0; next req blocked until refill.
- Leaking bucket: params = queue size + outflow rate. Con: burst fills the queue with old requests, new ones are dropped.
- Fixed window edge bug: limit 5/min, 5 requests at end of 2:00-2:01 + 5 at start of 2:01-2:02 = 10 in a 1-minute sliding window (2x the limit).
- Sliding log: store timestamps in Redis sorted set; remove those older than window start, add new, allow if count <= limit. Blocked timestamps are still stored (memory cost).
- Sliding counter: `count = current window + previous window x overlap %`. Example limit 7/min: prev 5, current 3, request at 30% into the minute -> 3 + 5 x 0.7 = 6.5 -> 6 < 7, allow.
- Race condition: two requests both read counter 3, both write 4 (should be 5). Use Lua/sorted set.
- Monitoring: rules too strict -> blocks valid requests, loosen; flash sale makes limiter useless -> switch to a burst-friendly algorithm (token bucket).
- Hard limit (never exceed) vs soft limit (exceed briefly). Limiting can also be at layer 3 by IP with iptables (this chapter is layer 7/HTTP).
- Client side: cache to avoid calls, don't send bursts, catch exceptions, retry with sufficient back-off.

## Pitfalls & bottlenecks
- Read-then-write counter in two steps -> race condition.
- `INCR` then `EXPIRE` as two commands: crash between them leaves a key with no TTL (user blocked forever); use one Lua script (supplementary note).
- Fixed window boundary spike.
- Counters in each server's RAM make the real limit = limit x server count.
- Redis failure: decide fail-open (default; limiter must not take API down) vs fail-closed (login, OTP, money transfer) (supplementary guidance).
- Trusting client-provided `X-Forwarded-For`; keying only by IP (NAT, botnets).

## Interview talking points
- Compare the 5 algorithms in a pros/cons table; explain the fixed-window boundary flaw.
- Counter in shared Redis; atomic update via Lua/sorted set; why sticky sessions fail.
- Say what happens when Redis dies (fail-open vs fail-closed) and set a short timeout.
- Return 429 with the three rate-limit headers; optionally queue blocked requests.
- Follow-ups: global limit across regions (split quota by region traffic, no per-request cross-region sync); hot key handling; token bucket vs sliding counter; rollout of new rules (shadow mode first).
