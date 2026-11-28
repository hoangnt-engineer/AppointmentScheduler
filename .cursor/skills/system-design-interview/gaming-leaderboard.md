# Real-time Gaming Leaderboard

## Problem & scope
- Online game: win a match = +1 point; all players on the board; new board each month; show top 10, a user's rank, optionally 4 players above and 4 below. Ties share a rank (tie-break optional). Real time, no batch.
- Non-functional: score updates reflected immediately; scalable, highly available, reliable.

## Back-of-envelope
- 5M DAU, 25M MAU, 10 matches/user/day. Users/s = 5M / 10^5 = ~50; peak 5x = 250.
- Score update QPS = 50 x 10 = ~500; peak 2,500. Top-10 fetch ~50 QPS (board loaded when game opens, once per day).
- Redis entry = 24-char user id + 2-byte score = 26 B; worst case 25M MAU x 26 B = 650 MB (x2 for skip list/hash overhead still fits one server).
- At 500M DAU (100x): 65 GB and 250,000 QPS -> must shard.

## High-level design
- Client wins -> **Game service** (validates win, server-side only) -> **Leaderboard service** -> **Leaderboard store** (Redis sorted set). Client calls the leaderboard service to read.
- API: `POST /v1/scores` (internal, game servers only; `user_id, points`), `GET /v1/scores` (top 10), `GET /v1/scores/{:user_id}` (rank).
- Data: Redis sorted set per month, e.g. `leaderboard_feb_2021` (member = user, score = points). MySQL `user` (id, display name) and `point` (user id, score, timestamp of win) for history and rebuilding Redis. Old months move to history.
- No message queue needed (only useful for fan-out to analytics/push notification services).
- Serverless variant (AWS): API Gateway -> Lambda (`LeaderboardFetchTop10`, `LeaderboardFetchPlayerRank`, `LeaderboardUpdateScore`) -> Redis + MySQL. Book recommends it when building from scratch.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Rank storage | SQL `ORDER BY` vs Redis sorted set | Redis sorted set: sorted in RAM, O(log n) update and rank. SQL sorts/scans millions of rows (tens of seconds), cannot cache (data constantly changes). |
| Who sets score | Client vs server | Server-side only; a man-in-the-middle/proxy can tamper with client-set scores. |
| Scaling Redis | Fixed partition by score range / hash partition (Redis Cluster) / DynamoDB | Book leans to fixed partition (easy top 10 and exact rank). Hash partition auto-shards but needs scatter-gather and has no simple user rank. |
| Rank on DynamoDB | Exact rank vs percentile | Percentile ("top 10-20%") from a cron-computed score distribution, assuming shards have similar distributions. |
| Persistence | Redis persistence vs replicas + MySQL | Read replica promoted on primary failure; rebuild from MySQL `point` table if the whole cluster dies. |
| Hosting | Self-hosted servers vs serverless | Serverless auto-scales, no ops (recommended). |
| Ties | Same rank vs tie-break | Redis Hash user id -> timestamp of latest win; earlier timestamp ranks higher. |

## Deep dive
- **Sorted set** = hash table (user -> score) + skip list (score -> user). Skip list: sorted linked list plus index levels (every other node per level); search 45 in 1,4,8,10,15,26,36,45,60,68 goes 1 -> 15 -> 36 -> 45. With 5 index levels, 11 nodes visited vs 62 in a plain list. Insert/search O(log n).
- **Commands**: `ZADD` O(log n); `ZINCRBY leaderboard_feb_2021 1 'mary1934'` O(log n); `ZREVRANGE ... 0 9 WITHSCORES` (top 10) O(log(n)+m); `ZREVRANK ... 'mary1934'` logarithmic. Neighbors: user at rank 361 -> `ZREVRANGE leaderboard_feb_2021 357 365`.
- **Fixed partition**: score range per shard (e.g. 1-1000 into 10 shards of 100). Needs evenly distributed scores (else adjust ranges); sharding in app layer. User's current shard from MySQL or a user -> score cache; when score crosses a range, delete from old shard and add to new. Top 10 = top of highest shard. Rank = local rank + number of users in higher shards (shard sizes via `info keyspace`, O(1)).
- **Hash partition**: Redis Cluster, 16384 slots, `slot = CRC16(key) % 16384` (not consistent hashing). Top 10 via scatter-gather: top 10 from each shard in parallel, merge/sort in app.
- **Sizing**: write-heavy, so provision 2x memory (for snapshots); measure with `redis-benchmark`.
- **DynamoDB**: GSI partition key `game_name#{year-month}`, sort key `score` creates a hot partition; fix with write sharding `game_name#{year-month}#p{user_id % n}`; reads scatter-gather over all partitions and merge.
- **Redis Hash** also maps user id -> user object to display top 10 without hitting the DB (cache top-10 profiles).
- SQL rank query needs `COUNT(*) WHERE score >= ...` scanning the table even with an index + `LIMIT 10`.
- Supplementary (not core book): `match_id` as idempotency key because `ZINCRBY` is not idempotent and game servers retry on timeout.

## Pitfalls & bottlenecks
- SQL ranking: full sort/scan, uncacheable.
- Client-submitted scores can be forged.
- Hash partition: large K is slow, latency = slowest shard, user rank has no simple method.
- Fixed partition needs even score distribution and manual user migration between shards.
- Redis restart after crash is slow; need replicas and MySQL rebuild path (script replays `ZINCRBY` per row).
- Hot partition in DynamoDB without write sharding.

## Interview talking points
- Why SQL rank fails in real time; draw the skip list and justify O(log n).
- Know `ZINCRBY`, `ZREVRANGE`, `ZREVRANK` and their complexity.
- Compute 650 MB for 25M users; 65 GB and 250,000 QPS at 500M DAU.
- Fixed vs hash partition, and how to compute rank under fixed partition.
- Scores set server-side; tie-breaking by timestamp; recovery from MySQL.
- Expect: "exact rank at scale?" (percentile / local rank + higher shard counts), "Redis dies?", "duplicate score updates?"
