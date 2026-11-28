# Web Crawler

**Problem & scope**: Crawl for a search engine index: start from seed pages, follow links, collect HTML. 1B pages/month, HTML only, detect new and modified pages, store HTML up to 5 years, skip duplicate content.
Non-functional: scalability (parallelize), robustness (bad HTML, unresponsive servers, crashes, malicious links, traps), politeness (not too many requests to one site in a short time), extensibility (e.g. add images).

## Back-of-envelope
- QPS = 1B / 30 days / 24 h / 3,600 s ~ 400 pages/s; peak = 2 x QPS = 800.
- Average page 500 KB: 1B x 500 KB = 500 TB/month; 5 years: 500 TB x 12 x 5 = 30 PB.
- ~29-30% of web pages are duplicates.
- DNS lookup takes 10 ms - 200 ms.
- Supplementary (assumptions): compression ~5x + dedupe -> ~4.3 PB stored; ~1.6 Gbps ingest avg; frontier 1B URLs x 100 B = 100 GB (not RAM); bloom filter 10B URLs at 1% FP ~ 12 GB; compute is not the bottleneck, politeness and freshness are.

## High-level design
Loop: Seed URLs -> URL Frontier -> HTML Downloader (with DNS Resolver) -> Content Parser -> Content Seen? (hash) -> Content Storage -> Link Extractor -> URL Filter -> URL Seen? (bloom filter / hash table) -> URL Storage -> back to Frontier.

| Component | Role |
|---|---|
| Seed URLs | Starting points; whole-web crawl: split URL space by locality (popular sites per country) or topic (shopping, sports, health) |
| URL Frontier | URLs to download (hundreds of millions); "to download" vs "downloaded" |
| HTML Downloader / DNS Resolver | Fetch page by URL; URL -> IP |
| Content Parser | Parse + validate (bad pages are harmful); separate from crawl servers so crawling isn't slowed |
| Content Seen? | Compare page hashes (char-by-char too slow at billions) |
| Link Extractor | Relative -> absolute links (prepend host) |
| URL Filter | Drop certain content types, file extensions, error links, blacklisted sites |
| URL Seen? | Avoid re-adding URLs, extra server load, infinite loops |

Data stores: Frontier (mostly disk + in-memory buffers), Content Storage (mostly disk, popular content in memory), URL Storage / URL Seen (bloom filter or hash table), host -> queue mapping table, robots.txt cache, DNS cache.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Traversal | DFS vs BFS | BFS with FIFO queue (DFS depth can be huge). Needs politeness + priority layers since most links in a page point to the same host. |
| Frontier structure | Single FIFO vs front queues + back queues | Front queues (f1..fn, one per priority; prioritizer uses PageRank, traffic, update frequency) + back queues (b1..bn, one host per queue, one worker per queue, delay between fetches). More complex, needs host->queue mapping table. |
| Frontier storage | All RAM / all disk / hybrid | Hybrid: mostly disk, in-memory buffers for enqueue/dequeue, flushed periodically. |
| Content dedupe | Char-by-char vs hash | Hash/checksum: fast at scale, catches only exact duplicates. |
| URL dedupe | Bloom filter vs hash table | Bloom filter: low memory, false positives skip some new URLs. |
| DNS | Sync resolver vs own cache | Own DNS cache (domain -> IP) refreshed by cron; sync interface blocks threads. |
| Freshness | Recrawl policy | Recrawl by page update history; recrawl important pages more often. |
| Dynamic pages | Raw HTML parse vs server-side rendering | Render server-side before parsing (JS/AJAX generates links). |

## Deep dive
- Politeness: thousands of req/s to one host looks like DoS. Queue router uses mapping table (e.g. wikipedia.com -> b1); queue selector maps each worker thread to one back queue; worker fetches sequentially, optional delay.
- Priority: queue selector picks randomly but biased to high-priority front queues.
- robots.txt (Robots Exclusion Protocol): check before crawling, cache parsed rules, refresh periodically. Example: `User-agent: Googlebot` / `Disallow: /creatorhub/*`.
- Performance: distributed crawl (partition URL space, many downloader servers/threads), DNS cache, locality (servers near hosts), short timeout (drop slow hosts).
- Robustness: consistent hashing across downloaders; save crawl state to storage and restart from it; exception handling; data validation.
- Extensibility: plug-in modules after Content Seen? (PNG Downloader, Web Monitor for copyright/trademark violations).
- Spider trap: e.g. `/foo/bar/foo/bar/...` infinite; mitigate with max URL length; no automatic fix for all; sites with abnormally many pages get manually checked, then excluded or filtered.
- Noise: ads, code snippets, spam URLs have no value; remove.
- Supplementary: lease URLs from frontier (lease expiry returns URL if fetcher dies); shard frontier and URL Seen? by host hash so politeness is local; conditional GET (ETag/If-Modified-Since); simhash for near-duplicates; block private IPs after DNS resolve (SSRF).

## Pitfalls & bottlenecks
- Pure BFS hammers a single host and ignores page quality.
- Whole frontier in RAM (not durable/scalable) or all on disk (slow).
- Bloom filter false positives drop some new URLs (fine for ordinary pages; recheck exact store for high-priority).
- Spider traps; no depth/URL-length limit.
- Big hosts with millions of URLs starve other queues (cap per-host URLs in frontier) (supplementary).
- Treat robots.txt 5xx as disallow-all until fetched (supplementary).
- SSRF via links to internal IPs; gzip bombs, huge HTML (limit size, sandbox parser).
- Storing 30 PB raw without compression or dedupe.

## Interview talking points
- Compute 400 pages/s, 800 peak, 30 PB over 5 years.
- Draw the loop and explain front queue (priority) vs back queue (politeness).
- Dedupe in two places: content hash and URL bloom filter.
- Mention robots.txt, DNS cache, timeouts, spider traps, hybrid disk/RAM frontier.
- Wrap-up topics: server-side rendering, spam filtering, DB replication/sharding, stateless servers for horizontal scale, analytics.
- Follow-ups: why shard frontier by host; bloom filter false positives; when to recrawl; near-duplicate detection; JS-generated links.
