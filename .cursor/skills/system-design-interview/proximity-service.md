# Proximity Service (Yelp / "nearby" search; geospatial index)

## Problem & scope
- Functional: return all businesses within a user-chosen radius of (latitude, longitude) (max 20 km; UI levels 0.5, 1, 2, 5, 20 km); owners add/delete/edit businesses with changes effective the next day (no real-time); users view business details. Slow-moving users, no continuous refresh.
- Non-functional: low latency; location is sensitive data (GDPR/CCPA); high availability and scale for peak load in dense areas.
- Interviewer wants the geospatial index explained, not just "Redis or PostGIS".

## Back-of-envelope
- 100M DAU, 200M businesses, 5 searches/user/day; seconds/day rounded to 10^5.
- Search QPS = 100M x 5 / 10^5 = 5,000.
- Quadtree memory ~1.71 GB; geohash cache ~5 GB (8 B x 200M x 3 precisions). Both fit one server, so scale reads with replicas, not shards.
- Extension (assumptions): peak x5 = 25,000 QPS; each search ~10 Redis ops (9 cells + 1 MGET) -> ~250,000 ops/s; business table ~200 GB; read:write ~1,000:1.

## High-level design
- API: `GET /v1/search/nearby?latitude=&longitude=&radius=` (radius optional, default 5000 m) -> `{ total, businesses[] }` (paginated, only fields needed for results page). Business CRUD: `GET/POST /v1/businesses`, `PUT/DELETE /v1/businesses/{:id}`.
- Data model: `business(business_id PK, address, city, state, country, latitude, longitude)` + geospatial index table. Read-heavy -> relational DB (MySQL).
- Components: Load balancer (one DNS entry, routes by URL path) -> LBS (read-only, stateless, scales horizontally) and Business service (writes low QPS, detail views high QPS peaks). DB cluster: primary + 3 replicas, async replication (lag acceptable since data not real-time). Both services stateless, autoscale, multi-region/AZ.
- Final search flow (500 m example, lat 37.776720, long -122.416730): LBS maps radius -> geohash length (500 m -> 6), computes own cell + 8 neighbors, reads business IDs for each cell from Redis Geohash in parallel, fetches business objects from Redis Business info, computes distance, ranks, returns. Business service checks Business info cache first, falls back to DB; nightly job refreshes cache.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Index family | 2D lat/long range, even grid, geohash, quadtree, Google S2, (R-tree, cartesian tiers) | Geohash or quadtree in interviews. 2D `BETWEEN` on lat and long scans the table; each single-dimension index returns a huge set and intersecting them is costly. Even grid: skewed density, cannot adapt cell size, neighbors hard. S2 is powerful but hard to explain |
| Geohash vs quadtree | - | Geohash: easy, no tree, easy updates (delete row by geohash + business_id), fixed cell size per precision. Quadtree: adaptive to density, supports k-nearest by expanding until k found, but built in memory at startup (minutes), updates need locking + rebalancing |
| Geohash table layout | JSON array per geohash vs one row per (geohash, business_id) | One row per pair, compound key: add/remove without locks. Array needs read/scan, duplicate checks, row lock |
| Scaling DB | Shard geo index vs read replicas | Replicas: table is tiny (fits one server), real load is CPU/network for reads. Sharding adds app-level complexity. Shard `business` table by `business_id` if needed |
| Cache | None vs Redis | Ask first whether a cache is needed (read-heavy, memory-sized, replicas raise throughput; benchmark). If used, key by geohash not raw lat/long (GPS jitter changes key constantly) |
| Too few results | Return few vs expand | Either return only in-radius results, or drop last geohash char to use parent cell and repeat until enough |
| Filtering (hours/type) | Index vs post-filter | Few businesses per cell: fetch IDs, then objects, then filter by hours/type (fields in business table) |

## Deep dive
- Geohash: repeatedly halve space; lat [-90,0]=0, [0,90]=1; long [-180,0]=0, [0,180]=1; interleave long bit then lat bit; base32. Google HQ `9q9hvu`, Facebook HQ `9q9jhr` share prefix `9q9`.
- Cell size by length: 4 = 39.1 x 19.5 km; 5 = 4.9 x 4.9 km; 6 = 1.2 km x 609.4 m; 7 = 152.9 x 152.4 m. Only 4-6 are useful. Radius -> length (smallest cell still covering circle): 0.5 km -> 6, 1 km -> 5, 2 km -> 5, 5 km -> 4, 20 km -> 4 (book text elsewhere lists 4/5/5/6; cache at precisions 4, 5, 6 either way).
- Boundary pitfalls: (1) nearby points may share no prefix (across equator/prime meridian; e.g. `u000` and `ezzz` in France, 30 km apart); (2) long shared prefix but different cells at a border. Fix both: always query current cell + 8 neighbors (neighbor geohash computed in constant time).
- Quadtree: recursively split until each leaf has at most 100 businesses (tunable); in-memory per LBS server, built at startup. Memory: leaf = 4 x 8 B corner coords + 100 IDs x 8 B = 832 B; internal node = 32 B + 4 pointers x 8 B = 64 B; leaves = 200M / 100 = 2M, internal ~0.67M -> ~1.71 GB. Build O((N/100) lg(N/100)), minutes for 200M. Query: walk root -> leaf; if < 100 businesses, add neighboring cells.
- Quadtree ops: server cannot serve while building -> roll out a few servers at a time (blue/green over whole cluster would hammer DB loading 200M rows); updates via gradual rebuild (next-day effect makes brief staleness OK) or in-place edit (needs multi-thread locks, rebalancing).
- Cache: `geohash -> list of business IDs`; `business_id -> business object`. On miss: `SELECT business_id FROM geohash_index WHERE geohash LIKE '{:geohash}%'`, store in Redis with 1-day expiry. On add/update/delete: update DB, invalidate cache (easy: few writes, no locks).
- S2: maps sphere to 1D with Hilbert curve; Region Cover (min/max level, max cells); good for geofencing.
- Who uses what: Geohash - Bing Maps, Redis, MongoDB, Lyft; Quadtree - Yext; both - Elasticsearch; S2 - Google Maps, Tinder.
- Regions/AZs: lower latency, spread dense areas (Japan, Korea), data-residency laws via DNS routing to in-country region.
- Extension (not in book): PostGIS alternative `GEOGRAPHY(POINT,4326)` + GIST index with `ST_DWithin`; nightly job idempotently resets business cells and overwrites (not deletes) cache keys; do not log raw lat/long (truncate to geohash 5).

## Pitfalls & bottlenecks
- Raw lat/long as cache key; sharding the geo index prematurely; adding cache by habit.
- Searching only the own cell (forgetting 8 neighbors); assuming shared prefix == close and vice versa.
- Mass cache invalidation after the nightly job stampedes the cache/DB (overwrite with TTL jitter).
- Dense cell (e.g. downtown) hot key: in-process cache, more read replicas, finer cells (quadtree adapts automatically).
- Real-time/WebSocket for data that only changes daily.
- Location privacy (GDPR/CCPA).

## Interview talking points
- Why 2D lat/long index fails; map 2D -> 1D.
- Geohash halving, radius-to-length table, the two boundary problems and the 8-neighbor fix.
- Quadtree memory math (1.71 GB) and why replicas, not shards.
- Geohash vs quadtree comparison, quadtree startup/rollout trap; cache key = geohash.
- Follow-ups: k-nearest (quadtree expands naturally; geohash goes to parent cell), too few results, moving users (re-query only when geohash cell changes), business moved address, text + location search (Elasticsearch), measuring quality with recall@20.
