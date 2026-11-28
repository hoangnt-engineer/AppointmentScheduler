# Batch Processing (Chapter 10)

Batch systems take bounded input files and optimize **throughput** rather than interactive response time. MapReduce is largely superseded by dataflow engines, yet its mechanics explain distributed joins, skew, and immutable outputs.

## Concept

### Unix Tools & Philosophy

```bash
# Top 5 most-requested URLs in nginx access logs
cat access.log | awk '{print $7}' | sort | uniq -c | sort -r -n | head -n 5
```

Try single-machine Unix tools before building a cluster. Two aggregation strategies: in-memory hash table (memory scales with distinct keys, not total lines) vs. external sort-merge (`GNU sort` spills sorted chunks to disk and merges sequentially across cores, scaling past RAM). Unix succeeds via single-purpose tools, uniform newline-delimited byte streams (`stdin`/`stdout`), decoupling logic from wiring, and immutable inputs enabling safe mid-pipeline inspection. Limitation: single machine only.

### MapReduce & HDFS

Distributed Unix processes over shared-nothing **HDFS** (central `NameNode` maps blocks; data blocks are replicated or erasure-coded). Four job stages:
1. Read and split input records (scheduler places map tasks on nodes holding block replicas: *"move compute to data"*).
2. Stateless `mapper` emits `(key, value)` pairs per record.
3. **Shuffle**: Partition mapper outputs via `hash(key) mod reducers`, sort to local disk, and pull/merge per reducer so identical keys arrive grouped.
4. `reducer` executes once per key with all values.

Multi-stage pipelines pass outputs via HDFS directories orchestrated by `Oozie`, `Airflow`, or `Luigi`.

### Joins in Batch

Batch jobs have no indexes and read full datasets—never issue remote per-record DB/API calls inside a batch job (RTT limits throughput, overloads live OLTP DBs, and reads mutable non-deterministic state). Copy reference datasets into HDFS/lake storage alongside event logs instead.

- **Reducer-side Sort-Merge Join**: Mappers emit `(userId, event)` and `(userId, profile)`; **secondary sort** puts profile before events; reducer holds one user profile in RAM and joins events with zero network calls. Handles `GROUP BY` and sessionization similarly.
- **Handling Hot-Key Skew**: One celebrity key stalls one reducer and blocks job completion. Mitigations:
  - **Pig skewed join**: Sampling job finds hot keys; hot-key records scatter across random reducers while the join partner is replicated to all those reducers.
  - **Hive skewed join**: Declares hot keys in metadata and uses map-side join for them.
  - **Two-stage skewed `GROUP BY`**: Stage 1 groups by random sub-buckets; Stage 2 aggregates partial sums.

### Mapper-Side Joins

Skip sorting and shuffling entirely by relying on physical input assumptions (tracked in `HCatalog` / `Hive metastore`):

| Join Type | Input Assumption | Mechanism |
|---|---|---|
| **Broadcast hash join** | One input fits in mapper RAM (hundreds of MB) | Every mapper loads small table into in-memory hash map, streams large input blocks |
| **Partitioned hash join** | Both inputs share identical key, hash function, and partition count | Mapper `N` loads only partition `N` of the smaller table |
| **Map-side merge join** | Identically partitioned **and** identically pre-sorted | Mappers merge streams sequentially with minimal RAM |

### Immutable Batch Outputs

Never update production databases row-by-row from reducers (RTT bottleneck, hundreds of parallel tasks crush prod DBs, retries and speculative execution create duplicates and break all-or-nothing atomicity). Instead, build immutable output files (`Voldemort`, `HBase` bulk load, or staged tables/indexes) and switch atomically, retaining prior outputs for instant rollback on human code bugs.

### Hadoop vs. MPP & Beyond MapReduce

- **Hadoop data lake advantages**: Stores raw schema-less bytes first (*sushi principle*: raw ingredients preserve flexibility), supports arbitrary non-SQL code (ML features, image processing), and survives frequent preemption (Google MapReduce tasks saw `~5%/hour` preemption probability—`>10×` higher than hardware faults—whereas MPP queries abort completely on one node failure).
- **Dataflow engines (`Spark`, `Tez`, `Flink`)**: Eliminate wasteful intermediate HDFS materialization, redundant mappers, and stage barriers. Model pipelines as operator DAGs; keep intermediates in RAM/local disk; reuse JVMs; recover lost state via **lineage** (`Spark` RDD) or **checkpoints** (`Flink`)—requiring **strictly deterministic operators**.
- **Iterative graphs (`Pregel`: `Giraph`, `GraphX`)**: Vertices retain in-memory state across supersteps, receiving messages from the prior step; inactive subgraphs cost nothing.
- **SQL convergence**: `Hive`, `Pig`, and `Spark SQL` add cost-based optimizers, columnar projection pushdown, and vectorized execution.

## Trade-offs

- **MapReduce vs. Dataflow engines**: MapReduce favors coarse resilience on shared/preemptible clusters at high disk/network cost; Spark/Flink eliminate intermediate I/O and barriers for dramatic speedups while requiring deterministic recomputation.
- **Reducer-side vs. Mapper-side joins**: Reducer-side works with zero layout assumptions; mapper-side eliminates expensive shuffles when small-table or co-partitioning invariants hold.

## When to Use

| Join Condition | Batch Join Strategy | Spark Equivalent (Source Notes) |
|---|---|---|
| No partitioning or size assumptions | Reducer-side sort-merge join | `SortMergeJoin` |
| One side fits in RAM (few hundred MB) | Broadcast hash join | `BroadcastHashJoin` / `broadcast()` hint |
| Both inputs identically bucketed/partitioned | Partitioned hash join | Bucketed join |
| Extreme skew / hot keys | Skewed join / two-stage aggregation | Adaptive Query Execution (`AQE`) skew handling |

### Product Mapping (Source Notes)

| Need | Common Tools |
|---|---|
| Large-scale ETL, arbitrary code | `Spark` (`EMR`, `Databricks`, `Glue`), `Flink` (batch mode) |
| Ad-hoc analytical SQL | `BigQuery`, `Athena`/`Trino`, `Redshift`, `Snowflake` |
| Workflow orchestration | `Airflow`, `Step Functions`, `Dagster` |
| Storage formats | `Parquet` (columnar), `Avro` (row), `Iceberg` / `Delta Lake` (table snapshots) |
| Loading serving stores | Immutable bulk load (`DynamoDB` import, `Elasticsearch` bulk + alias swap, table rename) |

## Pitfalls

- **Remote DB/API calls per batch record**: Cripples throughput, hammers production OLTP, and produces non-reproducible output.
- **Unmitigated hot keys**: Single straggler reducer holds up the entire job.
- **Direct live-table batch writes**: Retries and partial failures corrupt live production tables.
- **Non-deterministic user functions**: Depending on hash-map iteration order, unseeded RNG, wall-clock time, or external calls breaks Spark lineage recovery and Flink replay.
- **Over-distributing small graphs**: If a graph fits in single-machine RAM, single-machine algorithms typically outperform distributed Pregel jobs.
- **Checklist**: Keep inputs immutable and swap outputs atomically; guarantee rerun idempotency; co-locate reference snapshots before joining; monitor per-task durations for skew; validate row counts/samples against previous runs before switching aliases.
