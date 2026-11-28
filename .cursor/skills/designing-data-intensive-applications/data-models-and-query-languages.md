# Data Models and Query Languages (Chapter 2)

Data models dictate both how code is written and how problems are framed. Modern architectures trend toward **polyglot persistence**—combining models where each fits best.

## Concept

### Relational vs. Document Models

- **Impedance mismatch**: Object models in application code do not align cleanly with relational tables/rows; ORMs reduce but cannot eliminate this gap.
- **Locality in Document (JSON) models**: One-to-many trees (e.g., LinkedIn profile with `positions` and `education` arrays) fit in a single document, retrieved in one query.
- **Normalization & N:1 / N:M relationships**: Storing `region_id` rather than `"Greater Seattle Area"` ensures uniform spelling, avoids ambiguity, allows single-place renaming, aids localization, and improves search. Meaningless IDs never need changing.
- **Why N:M creeps in**: As features evolve, string fields (companies, schools) become entities with their own pages, and cross-references (recommendations displaying the author's current avatar) turn 1:N trees into N:M graphs. Document DBs have weak `JOIN` support, forcing app-level multi-query joins or manual denormalization syncing.

### Historical Evolution

| Model | Characteristics | Outcome |
|---|---|---|
| Hierarchical (`IBM IMS`, 1968) | Nested tree of records, similar to JSON. Good for 1:N, poor for N:M, no `JOIN`. | Legacy maintenance |
| Network (`CODASYL`) | Records allow multiple parents; disk-pointer access paths navigated via cursors. Model changes forced query rewrites. | Lost |
| Relational (`Codd`, 1970) | Flat tables without fixed access paths; query optimizer picks execution paths. Build optimizer once, add indexes for new queries anytime. | Won |

Document DBs resemble hierarchical DBs only for nested 1:N children; for N:1/N:M, document references behave like foreign keys rather than CODASYL pointers.

### Schema-on-Read vs. Schema-on-Write

"Schemaless" is a misnomer: reading code still assumes structure. **Schema-on-read** (like dynamic type checking at runtime) defers schema enforcement to read code; **schema-on-write** (like static type checking) enforces schema in the DB.

```javascript
// Schema-on-read: handle legacy documents on read
if (user && user.name && !user.first_name) user.first_name = user.name.split(" ")[0];
```

```sql
-- Schema-on-write: relational migration
ALTER TABLE users ADD COLUMN first_name text;
UPDATE users SET first_name = split_part(name, ' ', 1);
```

Most DBs add columns via `ALTER TABLE` in milliseconds; **MySQL is an exception** (copies the whole table—use `gh-ost` or `pt-online-schema-change`). Full-table `UPDATE` is slow everywhere; prefer leaving columns `NULL` and backfilling on read.

### Query Languages: Declarative vs. Imperative & MapReduce

- **Declarative** (`SELECT * FROM animals WHERE family = 'Sharks'`, CSS `li.selected > p`): Specifies *what* result is desired, not *how* to fetch it. Concise, hides storage-engine changes (SQL makes no ordering promises unless requested), and parallelizes safely across CPU cores.
- **MapReduce**: Sits between declarative and imperative. `map` and `reduce` functions must be **pure** (no extra DB queries, no side effects) so the framework can run them anywhere, in any order, and retry on failure. MongoDB added its declarative aggregation pipeline (`$match`, `$group`) because writing coordinated MapReduce functions is harder—"NoSQL systems keep accidentally reinventing SQL."

### Graph Models

Fit densely connected data with variable-depth relationships (social networks, PageRank, road networks) and heterogeneous node types in one graph.

- **Property Graph** (`Neo4j`, or SQL adjacency tables): Vertices + edges (`tail_vertex`, `head_vertex`, `label`, `properties JSON`) with indexes on both ends. **Cypher** traverses variable hops cleanly (`:WITHIN*0..` in 4 lines vs. 29 lines of SQL `WITH RECURSIVE`):

```cypher
MATCH (person) -[:BORN_IN]-> () -[:WITHIN*0..]-> (us:Location {name:'United States'}),
      (person) -[:LIVES_IN]-> () -[:WITHIN*0..]-> (eu:Location {name:'Europe'})
RETURN person.name
```

- **Triple Stores & SPARQL**: Everything stored as `(subject, predicate, object)` triples (e.g., `(lucy, marriedTo, alain)`). Cypher borrowed its pattern syntax from SPARQL.
- **Datalog** (`Datomic`): Defines composable, reusable recursive rules. Powerful for complex logic, steeper learning curve.
- Unlike CODASYL, graphs impose no schema restricting edge types, allow direct lookup of any vertex by ID/index, have unordered nodes/edges, and support declarative queries.

## Trade-offs

- **Document model**: Fast 1:N cluster reads and flexible schemas vs. reading/rewriting entire documents on every update, no deep nested references, and weak `JOIN`s.
- **Relational model**: Strong constraints, `JOIN`s, and arbitrary new queries via indexes vs. impedance mismatch and rigid upfront schema migrations.
- **Hybrid convergence**: Relational engines with `JSONB` (PostgreSQL) or `JSON` (MySQL) and document DBs adding joins (`$lookup`) combine both—recommended direction by Kleppmann.

## When to Use

| Workload / Requirement | Recommended Model | Notes |
|---|---|---|
| User profiles, configuration, CMS content | Document | Keep documents bounded; avoid unbounded arrays |
| Orders, payments, inventory | Relational | Needs constraints, `JOIN`s, transactions |
| Social networks, fraud detection, recommendations | Graph | Variable-depth multi-hop queries |
| Products with variant attributes by category | Relational + JSON column | Hybrid model (author recommended) |
| Event logs, time-series analytics | Document or Columnar (see [storage-and-retrieval.md](storage-and-retrieval.md)) | Rarely needs N:M joins |

### Product Mapping (Source Notes)

| Product | Model | Practical Notes |
|---|---|---|
| `PostgreSQL` | Relational + `JSONB` (GIN index), recursive CTEs | Often covers all three needs at medium scale |
| `MySQL` | Relational + `JSON` | Use `gh-ost` for large-table migrations |
| `MongoDB` | Document, supports `$lookup` | `16 MB` max document limit |
| `DynamoDB` | Key-value / Document | Design tables around access patterns first; no `JOIN` |
| `Neo4j` | Property graph, `Cypher` | Native variable-length path traversals |
| `Elasticsearch` | Search document store | Do not use as system of record |

## Pitfalls

- **Document bloat**: Appending to embedded arrays (e.g., comments) forces full-document rewrites on each update and risks hitting size limits.
- **Hidden N:M growth**: Starting with a document store and later needing N:M links forces brittle application-side joins or out-of-sync denormalized copies.
- **Schema-on-read branch sprawl**: Legacy documents in mixed formats bloat read paths with conditional fallbacks.
- **Pre-design checklist**: List primary access queries before choosing a model; estimate maximum document size after several years; define migration strategy; index all hot queries.
