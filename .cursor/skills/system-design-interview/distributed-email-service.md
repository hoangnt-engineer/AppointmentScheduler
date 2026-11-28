# Distributed Email Service (Gmail-like)

## Problem & scope
- 1B users. Send/receive, fetch all emails, filter read/unread, search by subject/sender/body, spam and virus protection, attachments. Auth out of scope. Clients speak HTTP (not SMTP/POP/IMAP) in the interview.
- Non-functional: reliability (never lose email), availability (replication, partial failure), scalability, flexibility/extensibility (POP/IMAP are limited).

## Back-of-envelope
- Send QPS = 10^9 users x 10 sent/day / 10^5 = 100,000.
- Each user receives 40 emails/day; metadata (everything except attachment) avg 50 KB -> 730 PB/year.
- 20% of emails have attachments, avg 500 KB -> 1,460 PB/year.
- Conclusion: storage-heavy, needs a distributed DB. 82% of reads hit data younger than 16 days.

## High-level design
- Web servers (HTTPS: login, profile, all email APIs); Real-time servers (stateful, WebSocket, long-polling fallback) push new mail.
- Stores: Metadata DB; Attachment store (object store, S3, up to 25 MB); Distributed cache (Redis, recent emails); Search store (inverted index).
- API: `POST /v1/messages` (To, Cc, Bcc), `GET /v1/folders`, `GET /v1/folders/{:folder_id}/messages` (paginated), `GET /v1/messages/{:message_id}`. Default folders (RFC 6154): All, Archive, Drafts, Flagged, Junk, Sent, Trash.
- **Send flow**: client -> LB (rate limit) -> web server validates (e.g. size). Same-domain recipient: check spam/virus, insert into sender's Sent and recipient's Inbox directly. Otherwise valid -> **outgoing queue** (large attachments by reference in object store); invalid -> **error queue**. SMTP outgoing workers check spam/virus, save to Sent, send over SMTP to recipient's mail server.
- **Receive flow**: SMTP load balancer -> SMTP servers (acceptance policy bounces invalid mail early) -> large attachments to S3 -> **incoming queue** -> mail processing workers (spam, virus) -> storage/cache/object store -> online user: real-time server -> WebSocket; offline user: REST pull later.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Client protocol / storage | SMTP/POP/IMAP + Maildir vs HTTP/WebSocket + distributed stores | Distributed: Maildir (one file per email) has disk I/O bottleneck, no HA, poor for search/labels/threads. Cost: real-time servers are stateful. |
| Metadata DB | Relational / S3 / NoSQL / custom | Bigtable-like NoSQL (Cassandra-style model). Relational is poor for large rows and BLOB search; S3 poor for read flags/search/threads. Large vendors build custom DBs to cut IOPS. |
| Attachments | In DB vs object store | S3: Cassandra blobs should stay <1 MB; attachments too big for row cache. |
| Partitioning | By `user_id` | All of a user's data on one shard. Cost: no message sharing across users (acceptable). |
| Read/unread filter | Filter in app vs denormalize | Two tables `read_emails` / `unread_emails` with same key; NoSQL can only query on partition + clustering keys. Cost: dual writes, more code. |
| Consistency | Consistency vs availability | Consistency: single primary per mailbox; mailbox unavailable during failover. |
| Search | Elasticsearch vs custom engine | ES at small scale (two data copies to sync, rebuildable from main store); custom LSM-tree index embedded in datastore at Gmail/Outlook scale (one copy, fewer I/O). |
| Queues | Direct vs queued send/receive | Queues decouple workers, buffer spikes, enable retry; monitor queue size. |

## Deep dive
- **Email 101**: SMTP = server-to-server send. POP downloads and deletes (single device). IMAP keeps mail on server, headers first, multi-device. MX records give priority (lowest number tried first, fall back to next, e.g. 5, 10, 20, 30, 40 for gmail.com). Attachments are Base64/MIME.
- **Cassandra-style tables** (K = partition key, C = clustering):
  - `folders_by_user(user_id K, folder_id, folder_name)`
  - `emails_by_folder(user_id K, folder_id K, email_id TIMEUUID C desc, from, subject, preview, is_read)`
  - `emails_by_user(user_id K, email_id TIMEUUID C desc, from, to LIST, subject, body, attachments)`
  - `attachments(email_id C, filename K, url)`
  - Mark read = delete from `unread_emails`, insert into `read_emails`.
- **Threads**: headers `Message-Id`, `In-Reply-To`, `References`; client rebuilds thread with the JWZ algorithm.
- **Deliverability** (>50% of email is spam): dedicated IP; separate IPs for marketing vs transactional mail; warm up new IP gradually (2-6 weeks per Amazon SES); block spammers fast; process ISP feedback into three queues (hard bounce, soft bounce, complaint); authenticate with SPF, DKIM, DMARC.
- **Search with ES**: sync search; send/receive/delete events go async via Kafka, consumers update ES; group docs by `user_id` so a user lives on one node; offline reindex job. **Custom**: index writes are heavy -> LSM tree (level 0 in memory, levels 1-4 on disk, sequential writes); also separates rarely-changing email from frequently-changing folder/filter data.
- **Multi-DC**: US and Europe DCs replicate each other; users go to nearest; on network partition traffic fails over to the other DC.
- Wrap-up: dedupe identical attachments in S3 (check before store); compliance (PII, GDPR, lawful intercept); security (phishing, safe browsing, confidential mode, encryption).

## Pitfalls & bottlenecks
- Maildir/single-server storage does not scale or provide HA.
- Filtering by `is_read` in the app on large folders.
- Growing outgoing queue = recipient server down (retry with exponential backoff) or too few consumers (add consumers).
- New IP with no reputation lands in spam.
- Two copies of data (metadata store + ES) are hard to keep consistent.
- Real-time servers are stateful (connections must be managed).

## Interview talking points
- Numbers: 100,000 send QPS, 730 PB + 1,460 PB per year -> storage-bound.
- SMTP/POP/IMAP/MX basics; why Maildir fails.
- Queues, error queue, exponential backoff, WebSocket push; offline path via REST.
- Partition by `user_id`, TIMEUUID clustering desc, denormalized read/unread.
- Deliverability (dedicated IP, warm-up, feedback queues, SPF/DKIM/DMARC); ES vs LSM custom search; multi-DC and consistency during failover.
