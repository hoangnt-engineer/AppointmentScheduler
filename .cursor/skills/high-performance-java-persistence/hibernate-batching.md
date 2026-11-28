# Batching in Hibernate (Part II, ch. 13)

Hibernate only uses `PreparedStatement`, so batching is a config switch — but it is **off by default**, and several situations silently cut batches. Batch only groups **identical statements that are adjacent**, so let Hibernate reorder and avoid IDENTITY.

## Enable batching
```properties
hibernate.jdbc.batch_size=30        # global
```
```java
session.setJdbcBatchSize(10);       // per Session (Hibernate 5.2+); reset to null in finally
```
Off: persisting 3 Posts = 3 round trips. On: 3 INSERTs share one batch with 3 parameter sets.

## Batch INSERT
- **IDENTITY disables insert batching** (Hibernate must INSERT at `persist()` to get the id). No error or warning; only the log shows each INSERT sent separately. Use SEQUENCE (`identifiers-and-types.md`).
- **Interleaved cascade cuts batches:**
```java
for (int i = 0; i < 3; i++) {
    Post post = new Post("Post " + i);
    post.addComment(new PostComment("Good"));
    em.persist(post); // cascade persist comment
}
// without order_inserts: post, comment, post, comment, post, comment → 6 sends, 1 statement per batch
```
```properties
hibernate.order_inserts=true
# → INSERT post ×3 (1 batch), INSERT post_comment ×3 (1 batch); parent still before child
```

## Batch UPDATE
Same `batch_size`. Updating many Posts = one UPDATE batch; interleaving Post and PostComment cuts a batch at each type change → set `hibernate.order_updates=true` (two batches).

### Entities with `@Version`
UPDATE/DELETE get `AND version=?`; Hibernate checks affected row count and throws `StaleObjectStateException` on 0, so the driver must return correct per-statement counts.
- `hibernate.jdbc.batch_versioned_data`: `true` by default since Hibernate 5 (before, versioned entities had batching disabled).
- Oracle dialects before 12c (8i, 9i, 10g) disable it (old drivers return wrong counts); `Oracle12cDialect` enables it.
- Verify a driver: enable the property, run a contention-free batch update; no spurious optimistic lock exception = driver OK.

## Batch DELETE
Deleting many childless Posts = one DELETE batch. With `CascadeType.REMOVE`, child and parent DELETEs interleave and the batch is cut constantly. Four ways, worst → best:
1. **Cascade REMOVE:** loses batching.
2. **Delete children manually:** per post, remove each comment and set `comment.post = null`, `flush()`, then delete posts → one batch for comments, one for posts.
3. **Bulk HQL for children:** `delete from PostComment c where c.post in :posts`, then delete posts (batched). Must remove `orphanRemoval` and `CascadeType.REMOVE` from the mapping, otherwise Hibernate still SELECTs each child to delete it.
4. **`ON DELETE CASCADE` on the FK:** delete only the parent, one batch; DB deletes children.

**Pitfall (ON DELETE CASCADE):** don't load children the DB is about to delete. Modifying a child in the same session is fine (its UPDATE runs before the parent DELETE, which runs last). But if you `flush()` after deleting the parent and then modify the child, the UPDATE finds no row → `OptimisticLockException` (row count 0, expected 1).

## Full Spring Boot config (addendum)
```properties
spring.jpa.properties.hibernate.jdbc.batch_size=30
spring.jpa.properties.hibernate.order_inserts=true
spring.jpa.properties.hibernate.order_updates=true
spring.jpa.properties.hibernate.jdbc.batch_versioned_data=true
# MySQL: add to URL ?rewriteBatchedStatements=true
```

## Before/after: import 1000 posts × 4 comments
| Config | Sends | Note |
|---|---|---|
| IDENTITY | 5000 | each INSERT runs at persist |
| SEQUENCE `allocationSize` 1, no batch | 5000 INSERT + 5000 `nextval` | worse: extra sequence calls |
| SEQUENCE pooled 50, batch 30, no `order_inserts` | 5000 + 100 `nextval` | post/comment interleave → 1 statement per batch |
| SEQUENCE pooled 50, batch 30, `order_inserts` | 168 batches + 100 `nextval` | 34 post batches + 134 comment batches |
(Computed counts, not benchmarks — measure real time with datasource-proxy.)

## Verify with a test
```java
SQLStatementCountValidator.reset();
importService.importPosts(posts); // 1000 posts × 4 comments
SQLStatementCountValidator.assertInsertCount(5000); // logical statements
// and check datasource-proxy log shows "Batch:True, BatchSize:30"
```
