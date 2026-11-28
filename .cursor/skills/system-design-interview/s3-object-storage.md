# S3-like Object Storage

## Problem & scope
- Buckets (globally unique name), upload/download objects, versioning, list objects by prefix. Both huge objects (GBs) and many small ones (tens of KB). Objects are immutable (replace or delete whole object, no in-place edit); write-once read-many (LinkedIn study: 95% of requests are reads).
- Non-functional: 100 PB/year, durability 6 nines, availability 4 nines (S3 itself: 11 nines durability across AZs), storage efficiency.

## Back-of-envelope
- Bottleneck: disk capacity and IOPS. 7200 rpm SATA does 100-150 random seeks/s.
- Sizes: 20% small (<1 MB, median 0.5 MB), 60% medium (1-64 MB, 32 MB), 20% large (>64 MB, 200 MB). Disk utilization 40%.
- Avg object = 0.2x0.5 + 0.6x32 + 0.2x200 = 59.3 MB.
- Objects = 10^11 MB x 0.4 / 59.3 = ~0.68 billion; metadata ~1 KB each -> ~0.68 TB.

## High-level design
- Split like UNIX inode vs disk: **metadata store** (name -> object ID, mutable) and **data store** (immutable bytes, only knows UUID).
- LB -> stateless API service -> IAM (authn/authz) + Metadata service (Metadata DB) + Data store (primary + 2 secondary).
- Data store: Data routing service (stateless, REST/gRPC) -> Placement service (chooses primary/replicas via virtual cluster map, heartbeats; 5 or 7 nodes with Paxos/Raft) -> Data nodes (store data, replicate, heartbeat with disk info).
- Model: `bucket(bucket_name, bucket_id, owner_id, enable_versioning)`, `object(bucket_name, object_name, object_version, object_id)`. Folders are fake (prefix strings like `abc/d/e/f/file.txt`).
- Upload: PUT bucket (IAM WRITE check, create metadata) -> PUT object -> API sends payload to data store, gets UUID -> API inserts metadata row `(object_name, object_id, bucket_id)`. Download: IAM READ check -> name -> UUID from metadata -> fetch by UUID.
- Block vs file vs object: object = flat, REST, cheap, huge scale, slower, for cold/binary data (not editable).

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Metadata vs data | Single store vs separated | Separate: optimize each independently. Cost: extra network hop to map name to UUID. |
| Small objects | One file per object vs append into large files | Append into large files (WAL-like): one file per object wastes 4 KB blocks and exhausts inodes. Needs mapping table + compaction. |
| Object-to-offset index | RocksDB (SSTable) vs relational (B+ tree) | SQLite per data node: read-heavy workload, B+ tree reads faster; local to node. |
| Durability | 3x replication vs erasure coding (EC) | Replication: no compute, fast write/read; 200% overhead, ~6 nines. EC 8+4: 50% overhead, ~11 nines, but parity compute, slower reads under failure, reads touch many nodes. Design focuses on replication; EC for cost. |
| Write ack | all 3 / primary + 1 / primary only | Trade consistency vs latency; all 3 = best consistency, highest latency; the other two are eventual. |
| Failure domains | node / rack / AZ | Spread replicas across AZs: doesn't raise the math durability but survives power/cooling/disaster. |
| Metadata sharding | by `bucket_id` / by `object_id` / `hash(bucket_name, object_name)` | Hash of both: bucket_id gives hotspots (billions of objects/bucket), object_id breaks name lookups. |
| Listing | Scatter-gather vs separate listing table | Denormalized listing table sharded by bucket ID so listing hits one DB (listing is rare). |

## Deep dive
- **Placement**: heartbeat missing >15 s (configurable) marks a node "down". New node's first heartbeat -> assigned ID, added to cluster map, told what to replicate. Lookup via consistent hashing. Primary writes locally, replicates to 2 secondaries, answers only when all are done.
- **Data file layout**: one read-write file per core (parallel writes to a single file are serialized), rolled to read-only at a few GB. Object is appended with its checksum after it; file-level checksum added before it becomes read-only.
- **Mapping table**: `object_mapping(object_id, file_name, start_offset, object_size)`.
- **Durability math (rough)**: 0.81% annual disk failure (Backblaze); all 3 copies failing = 0.0081^3 -> ~6 nines. EC 4+2 example: parity computed from data chunks, lost chunks rebuilt from survivors. 8+4: 12 chunks over 12 failure domains, tolerates 4 failures, reads need >= 8 healthy nodes. 1 GB: replication 3 GB vs EC 4+2 1.5 GB.
- **Checksum**: MD5 chosen; read checksum with data, mismatch = corrupt, fetch from another failure domain until 8 pieces (8+4) reconstruct the object.
- **Metadata size**: 1M customers x 10 buckets x 1 KB = 10 GB, fits one DB with read replicas.
- **Listing**: prefix is just a string; `/` beyond prefix collapses into common prefixes (`CA/`, `NY/`, `federal.txt`). Query: `SELECT * FROM object WHERE bucket_id = "123" AND object_name LIKE 'abc/%'`, common-prefix grouping in app code. Sharded pagination needs a per-shard offset in the cursor.
- **Versioning**: each PUT inserts a new row with new `object_id` and `object_version` (TIMEUUID); current version = largest TIMEUUID for that name. Delete inserts a **delete marker** as current version -> GET returns 404; old versions remain.
- **Multipart upload**: initiate -> `uploadID`; upload parts (e.g. 1.6 GB = 8 x 200 MB) each returning an ETag (MD5 of part); complete with uploadID + part numbers + ETags; assemble can take minutes; retry only failed parts; old parts become garbage.
- **GC / compaction**: garbage = lazily deleted, orphaned (aborted uploads), corrupted data. Collector copies live objects from e.g. `/data/b` to new `/data/d`, skips deleted ones, updates `object_mapping` in one DB transaction. Replication deletes on primary and replicas; EC 8+4 deletes on all 12 nodes.

## Pitfalls & bottlenecks
- One object per file: wasted blocks, inode exhaustion.
- Single read-write file = write bottleneck.
- Memory corruption at scale: need checksums.
- Sharded listing/pagination across hundreds of shards.
- Hot buckets if sharded by `bucket_id`.
- Placement service must stay available (quorum of 5/7 nodes).

## Interview talking points
- Compute 0.68B objects / 0.68 TB metadata from 100 PB.
- Why separate metadata/data (inode analogy); why not one file per object; SQLite offset lookup.
- Replication vs EC with numbers (6 vs 11 nines, 200% vs 50%).
- Upload/download/listing/versioning/multipart flows; GC via compaction.
- Expect: "how does listing work when sharded?", "how to detect corruption?", "what ack level?"
