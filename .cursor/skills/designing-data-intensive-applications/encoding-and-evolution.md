# Encoding and Evolution (Chapter 4)

Data outlives code: deployments update servers in minutes, while 5-year-old records remain in storage and old mobile clients update whenever users choose. Rolling upgrades run old and new code concurrently, requiring both compatibility directions.

## Concept

### Compatibility Directions

- **Backward compatibility**: Newer code reads data written by older code (easier—old schema is known).
- **Forward compatibility**: Older code reads data written by newer code (harder—old code must ignore unknown additions).

### Wire & Storage Formats

- **Language-specific serialization** (`Java Serializable`, `Python pickle`): Locked to one language, severe security risk (decoding instantiates arbitrary classes, enabling remote code execution on untrusted input), poor versioning, slow. Use only ephemerally.
- **JSON, XML, CSV**: Human-readable and ideal for cross-organization interchange, but JSON cannot distinguish integers from floats (numbers `> 2^53` lose precision in JavaScript, forcing Twitter to emit 64-bit tweet IDs as both number and string), lacks native binary strings (Base64 adds `33%` size overhead), and has optional/complex schemas.
- **Thrift & Protocol Buffers**: Replace field names with numeric **field tags** (`= 1`, `= 2`, `= 3`). `CompactProtocol` and `Protobuf` pack field type + tag into 1 byte and use `varint` integers (`1337` takes 2 bytes).
- **Avro**: Uses **no field tags**—values are concatenated back-to-back. Decoding matches **writer's schema** against **reader's schema** by field name (order may differ; extra writer fields are ignored; missing fields use reader defaults). `null` is not an implicit default—must declare `union { null, long } field = null`. Writer's schema is stored once in file headers, looked up by schema version ID per DB record, or negotiated on network connection handshake.

#### Encoded Size Comparison (Same Sample Record)

`{"userName":"Martin","favoriteNumber":1337,"interests":["daydreaming","hacking"]}`

| Encoding | Size | Reason |
|---|---|---|
| JSON (compact) | `81 B` | Field names repeated in every record |
| MessagePack | `66 B` | Binary encoding, still includes field names |
| Thrift `BinaryProtocol` | `59 B` | Replaces field names with numeric tags |
| Thrift `CompactProtocol` | `34 B` | Packs type + tag in 1 byte; `varint` numbers |
| Protocol Buffers | `33 B` | Similar to Thrift `CompactProtocol` |
| Avro | `32 B` | No tags; values packed strictly in schema order |

### Modes of Dataflow

1. **Via Databases**: Writing to a DB sends a message to your future self. Rolling upgrades mean new nodes write records read by old nodes—requiring forward compatibility as well.
2. **Via Services (REST & RPC)**: RPC's **location transparency** (making network calls look like local function calls) is fundamentally flawed: requests/responses can be lost, timeouts create an unknown third outcome, retries risk duplicate execution (requiring idempotency), latency varies from sub-ms to seconds, pointers cannot cross machines, and language types mismatch. Assume servers upgrade before clients -> backward compatibility on requests, forward compatibility on responses.
3. **Via Message Brokers** (`RabbitMQ`, `Kafka`): Asynchronous one-way buffering, redelivery on crash, location decoupling, and fan-out. Distributed actor frameworks (`Akka`, `Orleans`, `Erlang`) also require rolling-upgrade schema compatibility.

## Trade-offs

- **Thrift/Protobuf vs. Avro**: Protobuf excels at stable, hand-curated service contracts with codegen; Avro excels at dynamically generated schemas (e.g., relational table dumps—new columns auto-generate a new schema matched by name, whereas Protobuf requires manual tag assignment), at the cost of needing access to the writer's schema.
- **REST vs. Binary RPC (`gRPC`)**: REST over JSON is the default for public APIs (`curl`-debuggable, wide tooling); binary RPC shines for internal multi-language services needing compact payloads and strong contracts. Public APIs commonly maintain parallel versions (URL path, headers, or pinned per API key like Stripe).

### Safe Schema Evolution Matrix

| Change | JSON | Protobuf | Avro |
|---|---|---|---|
| Add field | Safe if consumers ignore unknown fields | Safe with new tag, `optional` only (never `required`) | Safe only with default value |
| Remove field | Safe only once no consumer reads it | Remove `optional` fields only; **never reuse tag** | Safe only if field had a default |
| Rename field | **Breaking** | Safe (tags identify fields, not names) | Via aliases (backward only) |
| Change type | Risky | Risky (e.g., `int32` -> `int64` truncates in old readers) | Safe only if Avro coercion rules allow |

## When to Use

| Context | Recommended Format | Rationale |
|---|---|---|
| Public APIs, external partners | JSON over REST + OpenAPI | Self-describing, debuggable everywhere |
| Internal high-throughput services, multi-language | Protobuf over gRPC | Compact, generated stubs, explicit tag evolution |
| Kafka event streams with multiple consumers | Avro or Protobuf + Schema Registry | Validates compatibility before deployment |
| Database dumps, data lakes | Avro or Parquet | Self-contained schema, auto-generated from tables |
| Short-lived single-language cache | Language-native format | Only when ephemeral and never fed untrusted input |

### Schema Registry Tooling (Source Notes)

Use `Confluent Schema Registry` or `AWS Glue Schema Registry` for Kafka (`BACKWARD`, `FORWARD`, or `FULL` compatibility modes), and `Buf` or `protolock` in CI to reject breaking Protobuf edits before merge.

## Pitfalls

- **Silent field loss on read-modify-write**: Even when the wire/storage format preserves unknown fields, old code loading a new record into an ORM object model omits `photoURL`, modifies another field, and overwrites the entire record—silently deleting `photoURL`. Verify ORM/app handling explicitly.
- **Reusing Protobuf tags or changing field semantics**: Permanently corrupts historical data decoding.
- **Adding non-defaulted fields in Avro or `required` fields in Protobuf**: Breaks backward/forward reading across versions.
- **Untrusted native deserialization**: Deserializing external `Java Serializable` or `pickle` payloads invites remote code execution.
- **Compatibility checklist**: Add only optional/defaulted fields; never reuse tags or change meanings; preserve unknown fields on pass-through consumers and read-modify-write paths; gate schema edits in CI; establish clear public API versioning.
