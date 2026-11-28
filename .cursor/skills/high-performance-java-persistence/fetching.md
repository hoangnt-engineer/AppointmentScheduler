# Fetching (Part II, ch. 14)

Fetching too much data is the most common JPA performance bug. With Hibernate one query can pull an entire entity graph unseen, and small test data hides it.

**Author's rule:** a transaction should fetch exactly what the current business logic needs. Display-only data (tables, dropdowns) → **DTO projection**. Data the user will edit (forms) → **entity**.
Why entity queries aren't a universal read tool: unused graph wastes DB/network/memory; entity queries are hard to paginate with child collections; dirty checking and optimistic locking only matter when data will be modified.

## DTO projection
```java
List<PostCommentSummary> list = em.createQuery(
    "select new com.example.PostCommentSummary(p.id, p.title, c.review) " +
    "from PostComment c join c.post p", PostCommentSummary.class).getResultList();
// SELECT p.id, p.title, c.review FROM post_comment c JOIN post p ...
```
Typed (unlike `Object[]`); constructor must match column order. Not in the Persistence Context → no snapshot, no dirty checking, **never `LazyInitializationException`**.

### Pagination
`setFirstResult(20).setMaxResults(10)` is translated per dialect (PostgreSQL `LIMIT 10 OFFSET 20`); Hibernate doesn't use JDBC `setMaxRows` because SQL syntax affects the plan.
- Needs `ORDER BY` on a unique column (combo); otherwise rows can duplicate or go missing across pages.
- Offset is fine only with narrow filters; large tables/deep pages → keyset pagination (`jooq.md`); Hibernate 5 needs native query.

### Native query DTO
JPA: `@NamedNativeQuery` + `@SqlResultSetMapping` + `@ConstructorResult` (verbose). Hibernate: `createSQLQuery(...).setResultTransformer(new AliasToBeanResultTransformer(Dto.class))`. Native SQL enables window functions and recursive CTEs.

**Case study — ranking comment trees** (top N trees by total score; tree score = sum of all comments in it):
- App-side: fetch all comments of the post as DTOs, then in Java map by id, attach children, sum per root, sort, take top N. No `ORDER BY` in SQL (it made the SQL ~20x slower). 35,000 DTOs processed in ~2.5 ms.
- DB-side: recursive CTE + `SUM(score) OVER (PARTITION BY root_id)` + `dense_rank() OVER (ORDER BY total_score DESC)` filtered by `rank <= :rank`; a `ResultTransformer` rebuilds the tree in one pass.
```sql
WITH RECURSIVE post_comment_score(id, root_id, post_id, parent_id, review, created_on, score) AS (
  SELECT id, id, post_id, parent_id, review, created_on, score
  FROM post_comment WHERE post_id = :postId AND parent_id IS NULL
  UNION ALL
  SELECT pc.id, pcs.root_id, pc.post_id, pc.parent_id, pc.review, pc.created_on, pc.score
  FROM post_comment pc JOIN post_comment_score pcs ON pc.parent_id = pcs.id
)
SELECT * FROM (
  SELECT *, dense_rank() OVER (ORDER BY total_score DESC) AS rank
  FROM (SELECT *, SUM(score) OVER (PARTITION BY root_id) AS total_score
        FROM post_comment_score) total
) ranked WHERE rank <= :rank
```
Result (20…34,880 comments): small data → app-side faster; large → DB wins (no tens of thousands of rows over the network). Moving processing closer to data is worth trying. PostgreSQL before 12 treats CTEs as an "optimization fence". Stored procedures suit loops/conditions/temp tables and can split a long job into small transactions fitting undo log.

## Query fetch size
JPA reads the whole ResultSet, so fetch size only affects round trips. PostgreSQL/MySQL fetch all, SQL Server adapts: defaults fine. Oracle default 10: a 50-row page = 5 round trips → hint `org.hibernate.fetchSize` per query or `hibernate.jdbc.fetch_size=50` globally (measure first; affects all queries).

## Fetching entities directly
**`find()`** lookup order: Persistence Context → 2LC (if enabled) → SQL. Same instance within a context = application-level repeatable read even on Read Committed; with optimistic locking prevents lost updates across requests.

**`getReference()`** — proxy without query, use when you only need to set an FK:
```java
Post post = em.getReference(Post.class, 1L); // no SQL
PostComment c = new PostComment("Great");
c.setPost(post);
em.persist(c);
// only: INSERT INTO post_comment (post_id, review, id) VALUES (1, 'Great', 2)
// with find() you'd get a useless extra SELECT post
```
The proxy runs SQL only when a property other than id is read.

**Natural id:**
```java
@NaturalId @Column(nullable = false, unique = true)
private String slug;

Post post = session.bySimpleNaturalId(Post.class).load("high-performance-java-persistence");
// 2 SQLs: id by slug, then entity by id; with @NaturalIdCache + 2LC both can be skipped
```
JPQL `where p.slug = :slug` costs 1 SQL but can't use the cache.

**Queries:** JPQL or Criteria; prefer JPA Criteria with generated Metamodel (`Post_.title`) so renames fail at compile time.

## EAGER vs LAZY
JPA defaults: `@ManyToOne`, `@OneToOne` = EAGER; `@OneToMany`, `@ManyToMany` = LAZY.
**Key point:** LAZY can be promoted per query (`join fetch`, entity graph); EAGER **cannot** be demoted per query (Hibernate ignores `javax.persistence.fetchgraph` for EAGER). So LAZY is far more flexible.

**EAGER ≠ JOIN:**
```sql
-- em.find(PostComment.class, 1L) with @ManyToOne EAGER: uses JOIN
SELECT pc.*, p.* FROM post_comment pc LEFT JOIN post p ON pc.post_id = p.id WHERE pc.id = 1
-- JPQL "select pc from PostComment pc": Hibernate IGNORES EAGER in the SQL
SELECT pc.* FROM post_comment pc
SELECT p.* FROM post p WHERE p.id = 1   -- then one SELECT per distinct post
SELECT p.* FROM post p WHERE p.id = 2
```
EAGER + JPQL = N+1; only explicit `join fetch` gives one statement.

**EAGER collections → Cartesian product:** Post with 20 comments and 10 tags, join fetch both = 200 rows per post; 100 posts = 20,000 rows; 1000 posts × 50 comments × 5 tags = 2.5M rows. Without join: 2000 secondary queries. Several EAGER `List`s throw `MultipleBagFetchException`. Author: EAGER collections are "a very bad idea".

**Recommendation: make every association LAZY**, including `@ManyToOne(fetch = FetchType.LAZY)`; each query decides what to fetch.

## N+1 and catching it
```java
List<PostComment> comments = em.createQuery("select pc from PostComment pc", PostComment.class)
    .getResultList(); // 1 query
for (PostComment pc : comments) {
    log.info(pc.getPost().getTitle()); // each distinct post: +1 query
}
// Fix: "select pc from PostComment pc join fetch pc.post" → 1 query
```
Three ways to fetch associations in one query: `join fetch`, entity graph (`javax.persistence.fetchgraph`), or `Hibernate.initialize(...)` before the context closes.

**Catch N+1 in tests:**
```java
SQLStatementCountValidator.reset();
List<PostComment> list = service.findCommentsWithPost();
list.forEach(pc -> pc.getPost().getTitle());
SQLStatementCountValidator.assertSelectCount(1);
// N+1 → SQLStatementCountMismatchException: Expected 1 statement(s) but recorded 3
```
Built on datasource-proxy `DataSourceQueryCountListener`; also `assertInsertCount/UpdateCount/DeleteCount` (verify batching really runs). **Author's rule:** when statements are generated automatically, assert statement counts in integration tests.

## LazyInitializationException and two anti-patterns
Thrown when accessing an uninitialized proxy/collection after the Session closed. Right fix: fetch enough before closing (`join fetch`, entity graph, `Hibernate.initialize`) or use DTOs. Wrong fixes: switch to EAGER, Open Session in View, `enable_lazy_load_no_trans`.

**Open Session in View (OSIV):** a filter opens a Session per request (ThreadLocal); service commits but the Session stays open; the view lazy-loads; filter closes it at the end.
- After the service transaction, each lazy load runs in **auto-commit**: each statement is its own transaction with a log flush → more I/O.
- Breaks layering: SQL generated in service and view; statement-count tests must cover all layers.
- View can only navigate associations → easy N+1; `@BatchSize`/`FetchMode.SUBSELECT` are global and affect every use case.
- Connection held during rendering → long lease time, slow pool.
Author: "a solution to a problem that shouldn't exist"; the root cause is using entities only for reading.

**`hibernate.enable_lazy_load_no_trans=true`:** each lazy load outside a transaction opens a new Session, connection and transaction; 50 lazy associations on a page = 50 connections and 50 log flushes. Treats only the symptom.
Update: Spring Boot enables OSIV by default (`spring.jpa.open-in-view=true`) and warns at startup. **Set it to `false`.**

## Join fetch collection + pagination
```java
em.createQuery("select p from Post p left join fetch p.comments order by p.id", Post.class)
  .setMaxResults(10).getResultList();
// WARN: firstResult/maxResults specified with collection fetch; applying in memory!
// SQL has NO LIMIT: loads all posts and comments, Java keeps 10 posts
```
Why: the collection must be fully loaded and `LIMIT` on joined rows would cut a post's comments. Memory disaster on big tables. Fix: paginate DTOs in SQL, or fetch a page of post ids first, then a second query `join fetch` comments for those ids.

## Lazy attributes and sub-entities
- `@Basic(fetch = FetchType.LAZY)` alone does nothing; needs bytecode enhancement `enableLazyInitialization=true` (getter rewritten; first call runs an extra SELECT for that column). Fits BLOB/CLOB but easily causes N+1, and enhancement applies to all attributes.
- **Sub-entity** is simpler: two entities mapped to the same table. `AttachmentSummary` without `content`, `Attachment` with `@Lob content`, both extending one `@MappedSuperclass`. Loading the summary skips the big column and it's still an editable entity.

## De-duplicating entity references
```java
select p from Post p left join fetch p.comments where p.title = :title
// Post with 2 comments → list contains the SAME Post twice
select distinct p from Post p left join fetch p.comments where p.title = :title
// no duplicates, but Hibernate 5 passes DISTINCT into SQL
```
SQL rows are already distinct (one comment each), so SQL `DISTINCT` adds a useless HashAggregate/sort on PostgreSQL. Since 5.2.2 use hint `hibernate.query.passDistinctThrough = false`: dedup in memory, no SQL `DISTINCT`. Update: Hibernate 6 dedups join-fetched entities automatically.

## Query plan cache
JPQL/Criteria compile to AST → SQL; native queries need parameter metadata extraction. Cached via:
- `hibernate.query.plan_cache_max_size` default 2048
- `hibernate.query.plan_parameter_metadata_max_size` default 128
Benchmark: cache size 1 makes Query creation much slower (recompiles each time), especially entity queries. Named queries have no plan-cache advantage over dynamic ones. Size it to hold all app queries; beware dynamically built queries (e.g. `IN` with varying parameter counts: each variant is an entry).

## Decision table — what to read with (addendum)
| Use case | Approach |
|---|---|
| form editing one aggregate | entity, `join fetch` exactly the relations the form needs |
| lists, tables, dropdowns, JSON APIs | DTO projection (JPQL constructor, Spring Data interface/record projection, jOOQ) |
| parents with children, paginated | two steps: page of parent ids, then `join fetch` children for those ids |
| reports, ranking, trees | native SQL or jOOQ with CTE, window functions |
| lookup by business key, read-heavy | natural id + 2LC |

## Spring Data: three ways to avoid N+1
```java
// 1. JPQL join fetch
@Query("select pc from PostComment pc join fetch pc.post where pc.post.id in :ids")
List<PostComment> findWithPost(@Param("ids") List<Long> ids);

// 2. EntityGraph
@EntityGraph(attributePaths = "post")
List<PostComment> findByReviewContaining(String text);

// 3. DTO projection (record), outside the Persistence Context
record CommentView(Long id, String review, String postTitle) {}
@Query("select new com.example.CommentView(pc.id, pc.review, p.title) " +
       "from PostComment pc join pc.post p")
List<CommentView> findViews();
```

## Stopping N+1 in CI
- Each important endpoint has an integration test calling `assertSelectCount`.
- `spring.jpa.open-in-view=false` so `LazyInitializationException` shows in tests instead of silently becoming N+1 in production.
- Never serialize entities straight to JSON (Jackson walks every lazy relation); return DTOs.
- Turn the "applying in memory" warning into an error: `hibernate.query.fail_on_pagination_over_collection_fetch=true` (5.2.13+).
