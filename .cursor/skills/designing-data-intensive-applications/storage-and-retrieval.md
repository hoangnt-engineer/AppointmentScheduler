# Storage and Retrieval (Chapter 3)

Understanding storage engine internals is essential for choosing and tuning databases. **Core index trade-off**: an index is a derived structure that speeds up reads while slowing down every write.

## Concept

### Append-Only Log & Hash Index (Bitcask)

- Simplest log DB: append `O(1)` sequential writes (fastest possible disk I/O), `O(n)` full-scan reads.
- **Bitcask (Riak default)**: In-memory hash map mapping `key -> byte offset`. Writes append and update offset; reads do 1 seek (or 0 via OS page cache).
- **Compaction & merging**: Split log into fixed-size segments; compact duplicates inside closed segments; merge compacted segments in background into new files while reads/writes continue on immutable old segments; swap atomically and delete old segments. Search newest-to-oldest segment.
- **Production mechanics**: Length-prefixed binary records (not CSV), tombstone markers for deletes, disk snapshots of hash maps for fast crash recovery, checksums for partial-write detection, single writer thread with concurrent readers.
- **Why append-only beats in-place overwrites**: Sequential writes outpace random seeks, concurrency/crash recovery avoid half-written values, merging prevents fragmentation. Limits: all keys must fit in RAM, and range queries (`kitty00000`..`kitty99999`) are unsupported.

### SSTables & LSM-Trees

**Sorted String Table (SSTable)**: Segment sorted by key with unique keys per segment. Advantages: mergesort-style merging larger than RAM, sparse in-memory index (one entry per few KB is enough to jump and scan), and block-level compression saving disk and I/O.

- **Write path**: Append to on-disk **WAL** (for crash recovery) + insert into balanced in-memory tree (**memtable**) -> when memtable reaches a few MB, flush as a sorted **SSTable** and discard corresponding WAL -> background compaction merges SSTables, removing overwritten keys and tombstones.
- **Read path**: Check memtable -> newest SSTable -> older SSTables.
- **LSM-tree engines**: `LevelDB`, `RocksDB`, `Cassandra`, `HBase` (inspired by `Bigtable`); `Lucene` (`Elasticsearch`, `Solr`) uses similar segmented structures for term dictionaries.
- **Bloom filters**: Memory-efficient probabilistic filter answering "definitely absent" or "maybe present" to avoid disk reads for nonexistent keys.
- **Compaction strategies**:
  - **Size-tiered** (`HBase`, `Cassandra`): Smaller/newer SSTables merge into larger/older ones. Fewer total writes, high temporary disk space needed during large merges.
  - **Leveled** (`LevelDB`, `RocksDB`, `Cassandra`): Key range split into non-overlapping SSTables per level (commonly ~10× capacity per level). More write amplification, faster reads (at most one SSTable per level per key), less disk space overhead.

### B-Trees

Standard relational index since 1970. Splits disk into fixed-size pages (commonly **4 KB**) with branching factors of a few hundred; updates overwrite pages in place, splitting full pages and updating parents (`O(log n)` depth).

- **Key capacity number**: A **4-level B-tree** with **4 KB pages** and **branching factor 500** holds up to **256 TB**—meaning nearly any key lookup requires only **3–4 page reads**.
- **Crash safety & concurrency**: Multi-page splits risk corrupt indexes or orphan pages on crash, so modifications hit a **WAL (redo log)** via `fsync` before modifying pages. Concurrent threads use lightweight **latches**.
- **Optimizations**: Copy-on-write (`LMDB`, eliminates WAL and enables snapshot isolation), key abbreviation in interior pages (`B+ tree`), sibling pointers for sequential range scans.

### Other Index Types

- **Secondary index**: Non-unique keys map to row ID lists or append row ID to make keys unique.
- **Heap file**: Index points to rows in an unordered heap (avoids duplication); growing rows leave forwarding pointers on relocation.
- **Clustered index**: Stores full rows directly inside the index (`InnoDB` always clusters on primary key, secondary indexes point to PK; `SQL Server` allows 1 clustered index/table).
- **Covering index**: Includes extra columns inside the index to satisfy queries without reading the heap/table (faster reads, larger index, slower writes).
- **Composite index**: `(last_name, first_name)` supports prefix queries `(last_name)` or `(last_name, first_name)`, useless for `(first_name)` alone.
- **Multi-dimensional index**: Range queries on 2+ dimensions (`latitude` + `longitude`, `(date, temp)`, RGB) use `R-tree` (`PostGIS` on `GiST`) or space-filling curves.
- **Full-text / fuzzy**: `Lucene` queries edit-distance matches using finite-state automatons over term keys.
- **In-memory DBs** (`VoltDB`, `MemSQL`, `Redis`): Fast primarily because they avoid encoding in-memory structures into disk formats (not because disk-based DBs lack OS cache), and support rich structures like Redis sets and priority queues.

### OLTP vs. OLAP & Column-Oriented Storage

Data warehouses maintain read-only analytical copies fed via **ETL**, typically modeled as a **Star schema** (central `fact` table up to tens of PB and >100 columns referencing `dimension` tables like date, product, store, customer) or **Snowflake schema** (further normalized dimensions; star is easier to query).

- **Columnar layout**: Analytical queries read 4–5 out of >100 columns across billions of rows. Storing each column in its own file (keeping identical row order across files) reads only needed columns.
- **Bitmap + Run-Length Encoding (RLE)**: High-repetition columns (e.g., 100,000 products across billions of sales) become per-value bitmaps compressed with RLE. `IN (30, 68, 69)` is bitwise `OR`; `product_sk = 31 AND store_sk = 3` is bitwise `AND`. Compressed vectors fit L1 cache for tight **vectorized processing** loops.
- **Sorting & writes**: Sort entire rows together (e.g., `(date_key, product_sk)`) so the primary sort column achieves huge RLE compression; `C-Store`/`Vertica` sort replicas differently per query pattern. Writes cannot insert mid-column, so updates buffer in an LSM-like in-memory store and bulk-merge into sorted column files.
- **Materialized views & data cubes**: Precomputed query caches/grids. Ultra-fast for anticipated aggregates, inflexible for ad-hoc predicates—keep raw data and cube only select queries.

## Trade-offs

### LSM-Tree vs. B-Tree

Rule of thumb: LSM-trees are typically faster for writes; B-trees are typically faster for reads. Always benchmark with your real workload.

| Dimension | LSM-Tree | B-Tree |
|---|---|---|
| Write amplification | Usually lower; sequential SSTable writes | Higher; writes at least twice (WAL + page) and rewrites full 4 KB pages for small edits |
| Storage footprint | Better compression, low fragmentation (especially leveled) | Page splits leave unused space inside pages |
| Read path | Must check memtable and multiple SSTables | Single canonical location per key |
| Tail latency | Background compaction contends for I/O, spiking `p99` | More predictable latency |
| Transactions | Keys span multiple segments | Each key in one place; straightforward key-range locking |

### OLTP vs. OLAP

| Dimension | OLTP | OLAP |
|---|---|---|
| Read pattern | Small number of records by key | Aggregations over massive row counts |
| Write pattern | Random, low-latency user inputs | Bulk ETL loads or event streams |
| Users | End users via application | Internal analysts |
| Data semantics | Current state | Historical event archive |
| Scale & bottleneck | GB–TB; disk seek time | TB–PB; disk bandwidth |

## When to Use

| Workload | Storage Engine | Common Products (Source Notes) |
|---|---|---|
| General OLTP, read-heavy, transactional | B-tree | `PostgreSQL`, `MySQL InnoDB`, `SQL Server`, `Oracle` |
| Write-heavy (logs, IoT, time series), data >> RAM | LSM-tree | `Cassandra`, `ScyllaDB`, `RocksDB`, `HBase` |
| Microsecond latency, working set fits in RAM | In-memory | `Redis`, `Memcached` |
| Full-text search, flexible multi-attribute filtering | Inverted index / LSM segments | `Elasticsearch`, `OpenSearch` |
| Analytical scans across billions of rows | Column-oriented | `ClickHouse`, `Redshift`, `BigQuery`, `Snowflake`, `Parquet` |

## Pitfalls

- **LSM compaction falling behind**: Disk write bandwidth is shared between incoming writes and compaction. SSTable engines usually do not auto-throttle writes—unmerged SSTables pile up, filling disks and degrading reads. Monitor pending compactions and SSTable reads per lookup actively.
- **PostgreSQL bloat**: Long-running transactions hold old MVCC row versions, blocking `VACUUM` and bloating tables/indexes.
- **Over-indexing**: Every extra index slows writes and increases SSD write amplification; remove indexes without real queries (`EXPLAIN ANALYZE`).
- **Analytics on OLTP**: Large scans evict hot OLTP pages from the buffer pool, hurting user response times; offload analytics to read replicas or warehouses.
- **"Column family" naming trap**: `Cassandra` and `HBase` column families store all columns of a row together—they are not column-oriented storage and do not use columnar compression.
- **Working set sizing**: Ensure the hot working set fits in database RAM.
