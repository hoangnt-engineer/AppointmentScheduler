# URL Shortener

**Problem & scope**: Turn a long URL into a short code (e.g. `https://tinyurl.com/y7keocwj`) and redirect (301/302) when opened. 100M new URLs/day, shortest possible code, chars `0-9a-zA-Z`, no delete/update, highly available, scalable, fault tolerant. Read-heavy (10:1).

## Back-of-envelope
- Writes: 100M / 86,400 ~ 1,160/s. Reads (10:1): ~11,600/s.
- 10 years: 100M x 365 x 10 = 365B records. At 100 B per URL: 36.5 TB.
- Code length: smallest n with 62^n >= 365B: 62^5 = 916,132,832; 62^6 = 56,800,235,584; 62^7 = 3,521,614,606,208 (~3.5 trillion) -> **7 characters**.
- Supplementary (assumptions): real row ~250 B with indexes -> ~9.1 TB/year; 7-char space is ~10x oversized; cache ~34 GB for the hot 20% of reads; peak read x5 ~ 58K/s.

## High-level design
- API: `POST api/v1/data/shorten {longUrl} -> shortURL`; `GET api/v1/{shortUrl} -> 301/302 + Location: longURL`.
- Data model: table `url(id PK, shortURL, longURL)` (in-memory hash table won't fit).
- Shorten flow (base 62): receive long URL -> already in DB? return existing code -> else get new ID from the distributed unique ID generator (e.g. 2009215674938) -> base62 -> `zn9edcu` -> store `(id, shortURL, longURL)`.
- Redirect flow: User -> LB -> web servers -> 1) cache `shortURL -> longURL` -> 2) on miss DB -> 301/302 with longURL. Not in DB = invalid code.
- Rate limiter against spam creation; stateless web tier; DB replication + sharding; analytics (clicks, time) need 302.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Redirect status | 301 Moved Permanently vs 302 Found | 301: browser caches, goes straight next time, less server load. 302: every click hits the shortener, enables analytics. |
| Code generation | Hash + collision handling vs base 62 of unique ID | See table below; base 62 avoids collisions but needs a unique ID generator and codes are guessable. |
| Code length | 6 vs 7 | 7 (62^7 ~ 3.5T >= 365B). |
| Collision check (hash approach) | DB lookup per attempt vs bloom filter | Bloom filter for quick checks; DB query each time is slow. |
| Read path | DB only vs cache | Cache `<shortURL, longURL>` aggressively: reads 10x writes. |
| Duplicate long URL | Return old code vs new code per user | Book: check DB and return existing; per-user dedup `(owner, url_hash)` if each user needs own stats (supplementary). |

| Hash + collision resolution | Base 62 conversion |
|---|---|
| Fixed code length | Length grows with ID |
| No ID generator needed | Needs unique ID generator (see `unique-id-generator.md`) |
| Collisions must be handled | No collisions |
| Next code unguessable | Guessable if ID increments by 1 (security risk) |

## Deep dive
- Hash approach: CRC32 of the sample URL = `5cb54054`; MD5/SHA-1 longer; all exceed 7 chars. Take first 7 chars; if it already exists in DB append a predefined string to the long URL and rehash until unique.
- Base 62 map: 0-9 -> '0'-'9', 10-35 -> 'a'-'z', 36-61 -> 'A'-'Z'. Example 11157: 11157/62 = 179 r 59 ('X'); 179/62 = 2 r 55 ('T'); 2 -> '2'; read backwards `2TX` (check: 2x62^2 + 55x62 + 59 = 11157).
- Supplementary caveats:
  - A 64-bit Snowflake ID in base 62 gives ~11 chars, not 7. To keep 7 chars use dense IDs < 62^7 (e.g. segment counter: `UPDATE id_segment SET max_id = max_id + step`).
  - Reverse lookup table `url_by_hash(long_url_hash PK, code)` (index hash, not long TEXT); shard by `code` for the main table and by `long_url_hash` for the reverse table.
  - Make codes unguessable but 7 chars via format-preserving permutation (Feistel) of the ID before base62.
  - Write-through cache at creation to avoid 404 from replica lag right after creating.
  - Click analytics sent asynchronously (Kafka), never blocking the redirect.

## Pitfalls & bottlenecks
- Truncating MD5 to 7 chars without handling collisions.
- Base 62 sequential IDs let attackers scan and harvest private links.
- 301 is cached by browsers and cannot be revoked; analytics lost for repeated clicks.
- Hot key (viral link): local in-process cache for seconds + CDN; cache stampede -> singleflight, TTL jitter.
- Scanning nonexistent codes hammers DB: bloom filter of issued codes, cache 404s, rate limit by IP.
- Phishing/malware, open redirect (allow only http/https), SSRF if fetching targets, PII in long-URL query strings.
- Code space exhausted at 10x scale (3,650B records > 62^7): move to 8 chars.

## Interview talking points
- Compute 1,160 writes/s, 11,600 reads/s, 365B records -> length 7.
- 301 vs 302 with a reason; hash vs base 62 and the guessability risk of base 62.
- Cache the read path; tie to unique ID generator (ch. 08) and rate limiter (ch. 05).
- Follow-ups: two users shorten the same URL; unguessable 7-char codes; link expiry (add `expires_at`, 410 Gone, never reuse expired codes); 100:1 read ratio (CDN/edge redirect); custom aliases (conditional write, length floor); migrating from MD5-based codes (keep all issued codes).
