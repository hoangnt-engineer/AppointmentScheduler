# Basic Types and Identifiers (Part II, ch. 9)

Principle: the PK is copied into every FK and index, so a compact key keeps the whole DB compact; the generator also decides whether Hibernate can batch INSERTs.

## Mapping elements
Basic type (column), embeddable (column group, no id, lives with parent entity), entity (has id, managed by the Persistence Context). Not every column must be mapped; you can have a root entity plus "sub-entities" with a subset of columns so each use case fetches only what it needs while keeping state management.

## Choosing column types
- **Boolean:** four Hibernate mappings: `BooleanType` (BIT), `NumericBooleanType` (0/1), `TrueFalseType` ('T'/'F'), `YesNoType` ('Y'/'N').
- Primitives (`int`, `boolean`) only for NOT NULL columns; nullable → wrapper (`Integer`).
- **Time:** time zones, leap seconds, DST complicate everything: store UTC, convert at the edges.
- **Numbers:** Oracle `NUMBER` up to 38 digits exceeds `long` → `BigDecimal`/`BigInteger`.
- **UUID:** native type (PostgreSQL `uuid`) most compact; `BINARY(16)` far better than `CHAR(36)` for row and index size.
- Example PostgreSQL `inet`: `VARCHAR(18)` costs 9–18 bytes; `inet` costs 7 bytes (smaller index), has network operators (`&&`), `host()`, `netmask()` and GiST index (9.4+): `CREATE INDEX ON event USING gist (ip inet_ops)`. Hibernate lacks it → immutable value class `IPv4` + `UserType` (base class `ImmutableType<T>`: `deepCopy` returns itself, `isMutable=false`; subclass writes `get()` from `ResultSet` and `set()` wrapping a `PGobject` of type "inet").
```java
@Type(type = "com.example.IPv4Type")
@Column(name = "ip", columnDefinition = "inet")
private IPv4 ip;
```
Immutable types are simpler: state doesn't change in the Persistence Context; to change, assign a new object.

## Natural vs surrogate keys
- Natural keys (national ID, VIN) carry business meaning but may lose uniqueness (same ID across countries); composite keys slow joins and bloat indexes.
- Key width is multiplied (copied to every FK, usually indexed): VIN `CHAR(17)` = 17 bytes, `INTEGER` 4, `BIGINT` 8. PKs should be immutable in practice.
- **UUID:** 128 bit (4x INT, 2x BIGINT), random → fragments clustered indexes (SQL Server, MySQL InnoDB). Only notable advantage: multi-master without sequence range partitioning. Author prefers numeric sequences.
| DB | Store UUID | Generate |
|---|---|---|
| Oracle | `RAW(16)` | `SYS_GUID()` |
| SQL Server | `uniqueidentifier` | `NEWID()`, or sequential `NEWSEQUENTIALID()` (guaranteed ascending until Windows restart) — important because PK is clustered by default |
| PostgreSQL | `uuid` | none built-in, app generates |
| MySQL | `BINARY(16)` | `UUID()` (can break statement-based replication; generate first, pass in) |
Hibernate UUID generators: `assigned` (default without `@GeneratedValue`), `uuid` (legacy 32-char hex, not RFC 4122), `uuid2` (RFC 4122; works with `UUID`, `byte[]`, `String` — use this).

## Number generators
### IDENTITY
DB auto-increment (SQL Server `IDENTITY`, MySQL `AUTO_INCREMENT`, Oracle 12c, PostgreSQL `SERIAL`). Cheap, but id exists only after INSERT runs; Persistence Context needs the id as entity key, so Hibernate **must run INSERT immediately at `persist()`**:
```java
entityManager.persist(post); // INSERT runs right here
// INSERT INTO post (id, title) VALUES (DEFAULT, 'Post 1')
```
**Pitfall:** write-behind broken and **batch INSERT silently disabled**. Updates/deletes still batch.

### SEQUENCE
SQL:2003 object (Oracle, SQL Server 2012+, PostgreSQL). `persist()` only calls `nextval` (cheap), INSERT deferred to flush → batching works. One sequence can serve many tables, supports pre-allocation and large increments for the app-side optimizer.

### TABLE
Emulates a sequence with a table: `SELECT next_val FROM hibernate_sequences WHERE sequence_name=? FOR UPDATE` → increment in app → `UPDATE ... WHERE next_val=? AND sequence_name=?` → commit. Must run in a **separate transaction** (extra connection / suspended JTA tx) because a real sequence isn't transactional but the row lock would otherwise be held to the end of the user transaction, serializing all inserts. Result: serialization + extra connection. Almost never use.

## Optimizers (many ids per DB call)
| Optimizer | Sequence value is | External clients (DBA, scripts) safe? |
|---|---|---|
| `none` | the id itself | yes, but one round trip per id |
| `hilo` | group number | **no**: external clients must know the algorithm or collide |
| `pooled` (default) | upper bound of the range | yes, just call `nextval` |
| `pooled-lo` | lower bound of the range | yes |

- hi/lo, increment 3: range for hi=h is `[3(h−1)+1 … 3h]`; sequence returns 1 → ids 1,2,3; returns 2 → 4,5,6. A script doing `nextval('seq')` gets 3 → collides.
- pooled, increment 3 (sequence starts 1, step 3): first call 1, second 4 → first range {2,3,4}; next call 7 → {5,6,7}; external script `nextval` = 10 uses ids 8–10 → no collision; next Hibernate call 13 → {11,12,13}. Sequence value always matches real ids.
- `pooled-lo`: sequence value is range start ({1,2,3}, then {4,5,6}); enable globally with `hibernate.id.optimizer.pooled.prefer_lo=true`.
```java
@Id
@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "post_seq")
@SequenceGenerator(name = "post_seq", sequenceName = "post_seq", allocationSize = 50)
private Long id; // DB sequence must have INCREMENT BY 50
```
**Pitfall:** `hibernate.id.new_generator_mappings` defaults to `false` in Hibernate 3/4: `@SequenceGenerator(allocationSize=3)` then uses the legacy hi/lo generator, breaking sequence sharing with external clients. Hibernate 5 defaults to `true`.

## Measured performance
- Inserting 50 Posts with increment 1/5/10/50: pooled significantly cuts id-generation time even though sequences are fast; TABLE + pooled helps but stays slower than SEQUENCE (row lock + extra connection).
- Concurrent inserts, up to 32 connections, batching on, pooled increment 100: IDENTITY (no batching) still beats TABLE; TABLE worsens with more threads; SEQUENCE beats both (optimizer + batching).
- **Rule: set the increment ≈ number of rows inserted per transaction.**
- Update (summarizer): Hibernate 6 dropped legacy generators. PostgreSQL 10+ has `GENERATED AS IDENTITY`, but with Hibernate SEQUENCE is still better for batching.

## Identifier strategy decision table (addendum)
| Strategy | Batch insert | Size | Use when |
|---|---|---|---|
| SEQUENCE + pooled | yes | 8 B | default for Hibernate on PostgreSQL, Oracle, SQL Server |
| IDENTITY | no (insert) | 8 B | MySQL or low-insert tables; heavy writes → jOOQ/JDBC |
| TABLE | yes | 8 B | almost never |
| random UUID (v4) | yes | 16 B | client-side ids, merging many sources; accept index fragmentation |
| time-ordered UUID (v7), TSID | yes | 16 / 8 B | distributed ids that still ascend so indexes don't fragment |
**Public ids:** ascending ids leak system size and allow enumeration; keep a numeric PK internally plus a unique UUID/slug column as public identifier.

## Checklist
- `allocationSize` equals sequence `INCREMENT BY` in the migration.
- Money columns `numeric`/`BigDecimal`, never `double`.
- Time in UTC (`timestamptz` or `hibernate.jdbc.time_zone=UTC`).
- Enums `EnumType.STRING`, not `ORDINAL` (inserting a value mid-list changes meaning of old data).
