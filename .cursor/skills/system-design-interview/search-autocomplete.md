# Search Autocomplete (typeahead / top-k most searched queries)

## Problem & scope
- Functional: given a prefix, return the 5 most popular queries starting with it (prefix match only, ranked by historical query frequency); collect queries and aggregate frequencies. English lowercase a-z only, no spell check, 10M DAU.
- Non-functional: ~100 ms response (anything slower feels janky), relevant, scalable, highly available when parts are slow/offline.

## Back-of-envelope
- 10M DAU x 10 searches/day x ~20 requests per query (one request per typed character; query = 4 words x 5 chars = 20 bytes).
- QPS = 10M x 10 x 20 / 24 h / 3,600 s ~ 24,000; peak = 2x ~ 48,000.
- 20% of daily queries are new: 10M x 10 x 20 B x 20% = 0.4 GB new data/day.
- Extension (assumptions): client debounce of 100 ms cuts 30-50% of requests; trie of ~100M distinct queries ~ 60-65 GB, ~10 GB after pruning rare queries (fits one machine's RAM).

## High-level design
- Two services:
  - Data gathering: Analytics logs (raw `query, time`, append-only, no index) -> Aggregators (periodic; weekly is enough) -> Aggregated data (`query, week start, frequency`) -> Workers (async weekly job builds trie) -> Trie DB -> weekly snapshot to Trie cache.
  - Query service: client -> LB -> API servers -> Filter layer -> Trie cache; on cache miss read Trie DB and refill cache (miss when cache server is out of memory or offline).
- Interfaces: `query(prefix)` -> top 5 (AJAX per keystroke; response `cache-control: private, max-age=3600`); `collect(query)` -> increments frequency.
- Trie DB: document store holding serialized trie snapshot, or KV with one key per prefix (e.g. `b -> [be:15, bee:20, beer:10, best:35]`).
- Naive v1: `SELECT * FROM frequency_table WHERE query LIKE 'prefix%' ORDER BY frequency DESC LIMIT 5`. Fine for small data, DB becomes bottleneck at 24,000 QPS.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Data structure | SQL LIKE vs trie | Trie (root = empty string, each node one char, up to 26 children; node frequency stored on query nodes) |
| Top-k lookup | Traverse subtree: O(p)+O(c)+O(c log c) | Cache top k at every node (k = 5-10): O(1); trades memory for time. Cost: updating a node forces updating all ancestors |
| Prefix length | Unbounded vs capped | Cap ~50 chars: prefix lookup O(1). Cost: no suggestions for longer prefixes |
| Update strategy | Real-time vs rebuild weekly | Rebuild weekly and swap: billions of daily queries would slow query service; top suggestions rarely change. Cost: misses trending queries (Twitter-like needs fresher data) |
| Trie updates | Per-node update vs rebuild | Rebuild; per-node update touches all ancestors, only OK for small tries |
| Removal | Delete from trie vs filter | Filter layer between cache and API servers (hate, violence, sexual, dangerous); lets rules change flexibly; physical delete from DB async so next build is clean |
| Sharding | By first letter vs shard map manager | First-letter split (a-m / n-z, up to 26 servers, then 2nd-level) is skewed (more words start with 'c' than 'x'). Shard map manager uses historical distribution, e.g. 's' alone, 'u'-'z' together; web server asks it which shard |
| Client side | - | AJAX (no page refresh), browser cache 1 h (`private, max-age=3600`: single user, no shared cache), data sampling (log 1 in N requests) |

## Deep dive
- Trie example: tree 10, try 29, true 35, toy 14, wish 25, win 50. k=2, prefix "tr": valid nodes tree:10, true:35, try:29 -> top 2 = [true:35, try:29]. Naive path worst case traverses the whole trie.
- Node-cache example: `b -> [best:35, bet:29, bee:20, be:15, buy:14]`, `bee -> [bee:20, beer:10]`, `bes -> [best:35]`.
- Update example: beer 10 -> 30 also updates ancestors bes, be, b: list becomes `[best:35, beer:30, bee:20, be:15]`.
- Data model tables: frequency table; analytics logs (`tree 2019-10-01 22:01:01`); aggregated (`tree: week 2019-10-01 12000`); Trie DB KV.
- Extension (not in book): immutable versioned builds with key `ac:{build_id}:{country}:{prefix}` plus pointer `ac:current:{country}`: atomic swap and rollback in seconds, all shards must serve the same `build_id` within a request; warm new cache before flipping the pointer; validate build (key count, popular prefixes non-empty) before release.
- Extension: blocklist read from config store, effective within ~60 s; rank by `distinct_users` to resist bot manipulation and PII exposure; fail open (empty suggestions, never block the search box); timeout ~30 ms on cache.
- Extension: serving layer is read-only so active-active multi-region is trivial.

## Pitfalls & bottlenecks
- SQL LIKE at 24,000-48,000 QPS.
- Traversing the whole subtree per request instead of caching top k.
- Synchronous trie update per search.
- Skewed first-letter shards.
- No filter for toxic suggestions; suggestions leaking personal data (phone numbers, names).
- Hot short prefixes (1-char): keep in RAM on each API server.
- Thundering herd when a new build goes live with a cold cache.
- Per-request LB cost can exceed server cost at 2B requests/day.

## Interview talking points
- Derive 24,000 QPS / 48,000 peak from one request per keystroke.
- Evolve SQL LIKE -> trie -> complexity analysis -> O(1) with prefix cap + top-k cache per node.
- Separate read path (trie cache) from write/aggregation path (log, aggregator, weekly workers).
- Browser cache, AJAX, sampling, filter layer; sharding skew and shard map manager.
- Follow-ups: multi-language (Unicode in nodes), per-country tries on CDN, trending queries (shrink working set via sharding, weight recent queries more, stream processing with Hadoop MapReduce/Spark Streaming/Storm/Kafka), spell check, personalization (take ~50 candidates, light ranker within ~20 ms), how fast to remove an offensive suggestion.
