# Google Maps (location updates + routing/ETA + map rendering)

## Problem & scope
- Functional: (1) user location updates, (2) directions with ETA (multiple modes: driving, walking, transit; multi-stop allowed but not the focus), (3) map rendering. Phones only. Road data (TBs of raw data) assumed available; traffic matters for accurate ETA. Out of scope: businesses/photos.
- Non-functional: accuracy (never give wrong directions), smooth navigation, low data and battery use, high availability and scale. 1B DAU.

## Back-of-envelope
- Tiles: each zoom level has 4x the tiles of the previous; zoom 21 ~ 4.4 trillion tiles (4,398,046,511,104). Tile = 256x256 PNG ~100 KB -> 440 PB at zoom 21; ~90% of surface is ocean/desert/empty and compresses 80-90% -> ~50 PB; lower levels shrink 4x each (50 + 50/4 + 50/16 ...) ~ 67 PB; total ~100 PB.
- Location updates: each user navigates 35 min/week -> 35B min/week = 5B min/day; GPS every second = 5B x 60 = 300B req/day / 10^5 = 3M QPS. Client batches every 15 s -> 200,000 QPS; peak = 5x = 1M QPS.
- Tile bandwidth: user at 30 km/h; tile ~200 m x 200 m ~100 KB; 1 km x 1 km = 25 tiles = 2.5 MB; 30 km/h -> 75 MB/h = 1.25 MB/min (no client cache). CDN: 5B min/day x 1.25 MB = 6.25B MB/day / 10^5 = 62,500 MB/s; over 200 POPs ~ 312 MB/s per POP.
- CDN hit ~10 ms from nearest POP vs ~300 ms from origin.

## High-level design
- Location service: client records GPS each second, sends batches of 15 points every 15 s (HTTP keep-alive); `POST /v1/locations` with `locs` array of (lat, long, timestamp). Writes to User location DB (Cassandra) and Kafka. Kafka consumers: traffic update service -> Traffic DB; ML personalization -> Personalization DB; routing tile processing service -> routing tiles in object storage; analytics -> Analytics DB.
- Navigation service: `GET /v1/nav?origin=&destination=` (Google Directions-like response: distance, duration, polyline, steps, geocoded_waypoints, travel_mode).
  - Geocoding service (address -> coordinates) -> Route planner orchestrating: Shortest path service (top-k shortest paths on routing tiles, ignores traffic, graph rarely changes so cacheable) -> ETA service (ML on current + historical traffic; hardest part is predicting traffic 10-20 minutes ahead) -> Ranker (apply user filters like avoid tolls/highways, sort fastest first, return top-k) -> Filter service. Updater services consume Kafka to update Traffic DB and routing tiles (new/closed roads) asynchronously.
- Map rendering: precomputed map tile images (static, per zoom level, named by geohash) served via CDN from origin S3; client computes tile URL, downloads tiles on zoom, pan, or leaving current tile while navigating.
- Data stores:

| Data | Store |
|---|---|
| Routing tiles (nodes, edges, neighbor refs; 3 resolutions) | Binary files in object storage (S3) sorted by geohash, heavily cached in routing service |
| User location (write-heavy) | Cassandra |
| Geocoding DB (read-heavy, rarely written) | Key-value store such as Redis |
| Precomputed map images | CDN backed by S3 |

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Tile generation | Render on request vs precomputed static tiles | Precomputed on fixed grid via CDN: on-request rendering is enormous compute and lat/long/zoom combinations are unbounded so cache is poor. Cost: store ~100 PB |
| Tile addressing | Geohash logic in client vs Map Tile Service | Service returns the tile + 8 neighbor URLs: client logic is hard to change (slow mobile releases). Cost: one extra hop |
| Tile format | Raster PNG vs vector tile (WebGL) | Vector: client draws roads/polygons, compresses much better, smooth zoom. Cost: client rendering |
| Location write path | Per-second vs batch | Batch 15 s: 3M -> 200K QPS (peak 1M), saves battery/data. Cost: up to 15 s data staleness |
| Location DB | CP vs AP | Cassandra (AP): 1M writes/s, old locations are quickly superseded so weak consistency is fine. Partition key `user_id`, clustering key `timestamp` |
| Road graph storage | In-memory graph vs DB rows vs files | Serialize adjacency lists into binary files per routing tile on S3: whole-world graph too big for memory; DB rows are an expensive way to store bits with no DB features |
| Affected-user lookup on traffic change | Scan all routes O(n x m) vs hierarchical | Store per user current tile + parent tiles up to the one containing origin and destination; only check if incident tile is inside the largest tile |
| Push to client for reroute | Mobile push, long polling, SSE, WebSocket | WebSocket: light on server, bidirectional. Push rejected (iOS payload limit 4,096 bytes, no web); long polling heavier; SSE one-way |

## Deep dive
- Map 101: Web Mercator projection (variant of Mercator); geocoding = address -> coordinates (e.g. 1600 Amphitheatre Parkway -> (37.423021, -122.083739)), reverse geocoding the opposite; geohashing here names map tiles and routing tiles.
- Routing tiles are hierarchical: local roads (small tiles), arterial roads linking districts (medium), highways linking cities/states (large); edges connect levels (a node on a street references a highway node in a bigger tile). Map tile PNG vs routing tile binary road data are different things. Routing tile processing service runs offline periodically.
- Shortest path (A* variant): convert origin/destination to geohash, load their tiles, traverse from origin tile, load neighbor tiles from object storage/local cache on demand (including other levels via cross-level edges), continue until best routes found.
- Adaptive ETA: track users currently navigating; keep all candidate routes per user; when congestion clears or traffic changes, recompute ETA and notify via WebSocket if a faster route exists.
- Zoom levels: 21 levels; zoom 0 = 1 tile (256x256); each level doubles tiles per dimension.
- Extension (not in book): version tile and routing-tile sets (version prefix in URL/key) so no CDN purge and no mixing versions in a route; Kafka partitioned by `user_id` for per-user ordering; `edge_speed(routing_tile, minute)` traffic table; `active_nav` table with `tile_l0/l1/l2`; client keeps already-downloaded route so navigation survives server failure; k-anonymity before publishing road speeds; coalesce rerouting users sharing the same origin/destination tile pair after a major closure.

## Pitfalls & bottlenecks
- Whole world graph in one machine's memory; sending GPS every second unbatched.
- Mobile push for reroutes (4,096-byte iOS limit); scanning all navigation sessions on an incident.
- No tile versioning, purging CDN on every map update; hardcoding geohash in client.
- Tile version switch makes all POPs miss at once (roll out by region/zoom, warm cache).
- Kafka consumer lag makes traffic/ETA stale (scale consumers, skip events older than ~2 min).
- Location history is highly sensitive personal data (GDPR); decouple identity from traffic data.
- Cassandra history grows to PBs: keep raw points ~30 days, then aggregates.

## Interview talking points
- ~100 PB of tiles; 3M -> 200K QPS (peak 1M) via 15 s batching.
- Precomputed tiles + CDN, with the 1.25 MB/min and ~312 MB/s per POP math; Map Tile Service vs client geohash.
- Hierarchical routing tiles with cross-level edges; shortest path (no traffic, cacheable) separated from ETA (ML, traffic-aware).
- Hierarchical tile filtering for affected users; Cassandra for location + Kafka fan-out to traffic, ML, tile processing, analytics.
- Follow-ups: multi-stop routing for DoorDash/Uber/Lyft (optimal visit order), vector tiles, why WebSocket, ETA accuracy measurement, wrong-way directions worse than a wrong ETA.
