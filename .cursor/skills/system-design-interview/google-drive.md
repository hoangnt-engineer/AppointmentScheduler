# Google Drive (file storage + sync; Dropbox/OneDrive/iCloud)

## Problem & scope
- Functional: upload/download (drag and drop), sync across devices, file revision history, sharing, notifications on edit/delete/share. Web + mobile, any file type, max 10 GB, 10M DAU. Out of scope: Google Docs-style collaborative editing.
- Non-functional: reliability (no data loss), fast sync, low bandwidth (mobile data), scalability, high availability, encryption at rest required.

## Back-of-envelope
- 50M registered users, 10M DAU, 10 GB free each -> 50M x 10 GB = 500 PB allocated (quota, not real usage).
- 2 uploads/user/day, avg 500 KB, read:write 1:1.
- Upload QPS = 10M x 2 / 24 / 3,600 ~ 240; peak = 2x ~ 480.
- Extension (assumptions): ~10 TB new data/day; storage, not egress, is the biggest cost (unlike YouTube). Metadata ~75 TB, must be sharded. ~6M concurrent long-poll connections.

## High-level design
- Evolution: (0) one server (Apache + MySQL + `drive/` dir with per-user namespaces) -> (1) disk fills, shard by `user_id % 4` -> (2) move files to S3 (replicated same/cross region) -> (3) add LB, stateless web servers, metadata DB split out with replication + sharding; no SPOF.
- Final components: Block servers, Cloud storage (S3) + Cold storage, API servers, Metadata DB (users, files, blocks, versions; no file bytes) + Metadata cache, Notification service, Offline backup queue.
- API (all authenticated, HTTPS): `POST /files/upload?uploadType=resumable` (simple for small files; resumable = get resumable URL, upload and monitor, resume if interrupted); `GET /files/download?path=...`; `GET /files/list_revisions?path=...&limit=20`.
- Metadata tables: `user`, `device` (with `push_id`), `workspace` (namespace/root), `file` (latest version info), `file_version` (read-only history), `block` (`block_id, file_version_id, block_order`: concatenate in order to rebuild a version).
- Upload flow (two parallel requests from client 1): (1) send file metadata to API -> DB stores with status `pending` -> notify; notification service tells client 2 "file being uploaded". (2) upload file to block servers -> split into blocks, compress, encrypt, upload to cloud storage -> storage callback to API -> status `uploaded` -> notify client 2.
- Download flow: notification service tells client 2 -> client requests new metadata from API -> gets block list -> fetches blocks via block servers from cloud storage -> rebuilds the file. Offline clients pull when back online (changes held in offline backup queue).

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Who chunks/compresses/encrypts | Block servers vs client uploads direct to cloud | Block servers (book): logic in one place (not rewritten for iOS/Android/Web), client-side encryption is easy to hack. Cost: two hops. Direct upload is faster but needs implementation on every platform |
| Bandwidth | Whole file vs delta | Blocks up to 4 MB (Dropbox) + delta sync (rsync-like) + compression (gzip/bzip2 for text): only changed blocks are sent. 10-block file with blocks 2 and 5 changed = at most 8 MB |
| Metadata DB | Relational vs NoSQL | Relational: ACID gives strong consistency; NoSQL would need ACID hand-written in sync logic. Cost: harder to scale, needs sharding |
| Cache consistency | Default eventual | Keep cache replicas and master consistent; invalidate cache on DB write |
| Notification channel | Long polling vs WebSocket | Long polling (Dropbox): one-way server-to-client, sparse notifications, no bursts; WebSocket's bidirectional channel is overkill. Cost: reconnect storm when a server dies |
| Conflicts | - | First processed version wins; the later one is conflicted: user sees both (local renamed e.g. `..._user 2_conflicted_copy_2019-05-01`), merges or overwrites |
| Storage saving | - | Account-level dedup by block hash; cap number of versions (documents can generate 1,000+ versions quickly; keep recent ones); move inactive data to cold storage (S3 Glacier) |

## Deep dive
- Block pipeline: split -> compress each block -> encrypt each block -> upload.
- Long polling mechanics: client holds a poll; on change, closes it and fetches latest from metadata server; after response or timeout, immediately opens a new one.
- Failure table:

| Component | Handling |
|---|---|
| Load balancer | Secondary takes over (heartbeat) |
| Block server | Other server picks up pending jobs |
| Cloud storage | Replicated across regions |
| API server | Stateless, LB reroutes |
| Metadata cache / DB master / slave | Replicas; promote slave, add new ones |
| Notification service | >1M long-poll connections per machine (Dropbox 2012); on death all clients reconnect (slow) |
| Offline backup queue | Replicated; consumers may re-subscribe |

- Extension (not in book): hash-check API (`/blocks/check` returns missing hashes) for dedup; conditional commit with `base_version` (optimistic concurrency, 409 on mismatch, `Idempotency-Key`); per-workspace monotonically increasing `journal(workspace_id, seq)` + `GET /changes?cursor=` as sync backbone; notifications are only a wake-up signal (cursor catch-up makes loss harmless); 410 Gone when cursor older than journal retention -> full rescan.
- Extension schema: `block_store(owner_id, block_hash, ref_count, tier)` for content-addressed dedup + GC; `file_acl`; shard by `workspace_id` so strong consistency stays within one shard; `UNIQUE(file_id, version_number)` catches racing commits.

## Pitfalls & bottlenecks
- Resending whole file per edit; using 500 PB allocated as the amount to buy.
- Notification server death: >1M clients reconnect at once (use jittered backoff, fewer connections per machine).
- Shared folder with tens of thousands of members: one commit wakes all long-polls (batch notifications, cache change lists).
- Orphan blocks from partial uploads; delete blocks only when no version references them (ref-count + periodic GC with grace period).
- Commit must not succeed before blocks are durable (DR ordering between metadata and blocks).
- Fixed-size chunking: inserting one byte shifts all later blocks (content-defined chunking fixes it at CPU cost).

## Interview talking points
- Compute 500 PB allocated and 240 QPS upload (480 peak).
- Evolve from one server to block servers + metadata DB + notification service.
- 4 MB blocks, delta sync, compression, encryption, dedup by hash; version cap and cold storage.
- Strong consistency via relational DB + cache invalidation; long polling over WebSocket with a reason.
- Compare block servers vs direct upload; follow-ups: split out a presence service, two offline devices editing the same file (conflict copy), offline-for-months client, how to share/revoke.
