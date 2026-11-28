# News Feed (Facebook/Instagram/Twitter timeline)

## Problem & scope
- Functional: publish a post; see friends' posts in reverse-chronological order. Web + mobile, text/image/video, max 5,000 friends, 10M DAU.
- Non-functional: fast feed read, auth + rate limit (anti-spam) on every request, media via CDN, scale to 10M DAU.
- Core question: fan-out on write or on read, and how to handle users with huge follower counts.

## Back-of-envelope
- Source gives only: 10M DAU, max 5,000 friends. One post by a 5,000-friend user = up to 5,000 feed-cache writes, so the friend limit drives fan-out cost.
- Extension (assumptions, not from book): 0.5 posts/user/day, 10 feed opens/day, avg 300 friends.
  - Posts ~58/s (peak ~116/s); feed reads ~1,160/s (peak ~2,300/s).
  - Fan-out writes: 5M posts x 300 = 1.5B/day ~17,400/s (peak ~35,000/s), about 15x the feed reads. Fan-out is the main load.
  - Feed cache (IDs only, 16 B each, cap 500/feed): 10M x 500 x 16 B = 80 GB (~160 GB in Redis sorted sets).
  - CDN is the biggest bandwidth and cost item (~100 TB/day assuming 1 MB of thumbnails per feed open).

## High-level design
- API: `POST /v1/me/feed` (content, auth_token); `GET /v1/me/feed` (auth_token).
- Two flows:
  - Publishing: LB -> web servers (auth, rate limit) -> post service (writes Post DB + Post Cache) -> fanout service -> news feed cache; notification service tells friends.
  - Building/reading: LB -> web servers -> news feed service -> read post IDs from news feed cache -> hydrate users (User Cache/DB) and posts (Post Cache/DB) -> JSON to client. Media from CDN.
- Stores:

| Store | Content |
|---|---|
| Post DB + Post Cache | posts |
| User DB + User Cache | user info (hydrate and filter) |
| Graph DB | friend relationships (also good for friend suggestions) |
| News Feed Cache | `<post_id, user_id>` rows, IDs only, configurable cap |

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Fan-out timing | Push (on write) vs pull (on read) | Hybrid. Push for most users (real-time, fast reads). Celebrities/many-follower users are pulled at read time to avoid hot keys and wasted writes on inactive users. Cost: two code paths, merge at read |
| Push downsides | Push to everyone | Celebrity post makes fanout workers back up, all feeds slow; most writes hit users who never open the app |
| Pull downsides | Pull for everyone | No precompute, slow reads (but fine for inactive users, no hotkey) |
| What feed cache stores | Full objects vs IDs | IDs only (`post_id, user_id`) with a cap per feed: saves memory; users rarely scroll thousands of posts so miss rate is low. Cost: hydrate on every read |
| Fan-out execution | Sync in post request vs async | Message queue + fanout workers: posting never waits for fan-out. Cost: friends see post slightly later |
| Relationship store | Graph DB vs adjacency table + cache | Graph DB (book); fits friend queries/suggestions. Cost: another DB to operate |
| Hot-key spreading | - | Consistent hashing helps spread load of hot keys |

## Deep dive
- Fanout service steps: (1) get friend IDs from graph DB; (2) get friend info from user cache and filter by settings (muted friends, selective sharing); (3) send friend list + post ID to message queue; (4) workers consume; (5) write `<post_id, user_id>` to news feed cache.
- 5-layer cache: News Feed (IDs), Content (post data, hot cache for popular + normal), Social Graph (follower/following), Action (liked/replied), Counters (likes, replies, followers, following).
- Extension (not in book): cursor pagination using last `post_id` (Snowflake, time-sortable), not offset, since the feed changes constantly.
- Extension: Redis `feed:{user_id}` ZSET, score = post_id, `ZADD` then `ZREMRANGEBYRANK 0 -501` to keep 500; `ZADD` of same member is idempotent so worker retries are safe.
- Extension: `is_celebrity` flag on user profile; `celeb_posts:{author}` ZSET (recent ~200 posts) merged with the user's feed by post_id at read time, dedupe.
- Extension (consistency): read-your-writes for the author (sync `ZADD` to own feed before 201); eventual (1-5 s) for friends; strong for visibility, so check permissions (block, delete, audience) at hydrate time, never trust the feed cache.

## Pitfalls & bottlenecks
- Push for everyone: celebrity post floods fanout workers.
- Storing full content per user feed: memory blowup, and edit/delete would need 5,000 updates.
- Offset pagination duplicates/skips items.
- Deleted posts or changed privacy still in feed cache: filter at hydrate (`deleted_at`), clean cache asynchronously.
- Hot read key (viral post): separate hot cache, short local copy in feed service.
- Thundering herd after cache restart: coalesce per-user rebuilds, lazy rebuild, throttle.
- Fan-out lag: skip long-inactive users and rebuild when they return.
- Cold feed (returning user): rebuild by pull (latest N posts of each friend, merge).

## Interview talking points
- Separate publishing flow from building flow; draw both.
- Compare push vs pull in a table, then pick hybrid and justify for celebrities.
- Fanout pipeline: graph DB -> filter -> queue -> workers -> feed cache of IDs; hydrate on read.
- Name the 5 cache layers; media through CDN.
- Scaling checklist: stateless web tier, DB sharding/replicas, cache heavily, multi-DC, queues to decouple, monitor peak QPS and feed refresh latency.
- Follow-ups: celebrity threshold (cost-based, e.g. pull when fan-out exceeds ~10,000 writes), how to delete a post from 5,000 feeds (soft delete + filter), moving to ranked feed (feed cache becomes candidate store, add ranking step).
