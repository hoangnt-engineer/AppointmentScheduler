# Flushing and Dirty Checking (Part II, ch. 12)

Hibernate doesn't write on setter calls. The Persistence Context is the L1 cache (a Map by id) and a write-behind buffer. Flush synchronizes memory → DB in a fixed order. Operations: `persist` (New → Managed), `merge` (copy detached state into a loaded instance), Hibernate `update`/`saveOrUpdate` (reattach without copy), `remove`. Delaying DML shortens row-lock time and enables batching.

## Flush modes
| Mode | When |
|---|---|
| JPA `AUTO` (default) | before every query (JPQL and native) and before commit |
| JPA `COMMIT` | only at commit |
| Hibernate `AUTO` | at commit; before HQL only if pending changes touch tables the query reads (smart flush). **Not before native SQL** (can't know which tables) |
| Hibernate `ALWAYS` | before every query |
| Hibernate `COMMIT` | only at commit |
| Hibernate `MANUAL` | only on `flush()` |

**Pitfall:** native query doesn't see just-persisted data (Hibernate native API, `FlushMode.AUTO`):
```java
session.persist(new Post("High-Performance Java Persistence"));
int count = ((Number) session.createSQLQuery("SELECT COUNT(*) FROM post")
    .uniqueResult()).intValue(); // count is missing 1
```
Fix: `.setFlushMode(FlushMode.ALWAYS)` on the query, or `.addSynchronizedEntityClass(Post.class)`. Through JPA `EntityManager`, Hibernate flushes before every query, so no issue.

## Action queue and fixed execution order
Each state change fires an event (`PersistEvent`, `MergeEvent`, `DeleteEvent`); default listeners queue an action. **IDENTITY inserts run immediately, not queued.** Cascade = Hibernate acts as if you called the operation on each child.

Flush order (fixed): `OrphanRemovalAction` → `EntityInsertAction`/`EntityIdentityInsertAction` → `EntityUpdateAction` → `CollectionRemoveAction` → `CollectionUpdateAction` → `CollectionRecreateAction` → `EntityDeleteAction` (last). Call order is preserved only within the same action type.

**Pitfall — remove then re-create with the same unique key:**
```java
Post post = em.find(Post.class, 1L); // slug = 'high-performance-java-persistence'
em.remove(post);
Post newPost = new Post();
newPost.setSlug("high-performance-java-persistence");
em.persist(newPost);
// at flush INSERT runs BEFORE DELETE → ConstraintViolationException on unique slug
```
Fix: `em.flush()` right after `remove()`. Better: UPDATE the old row instead of delete + insert (one UPDATE is cheaper).

## Dirty checking
At load Hibernate stores a snapshot (`Object[]` of property values). At flush it compares every property of every managed entity to its snapshot.
- Cost = total number of properties of all managed entities; one change still scans everything.
- Snapshot doubles per-entity memory.

### Keep the Persistence Context small
- **Read-only:** `session.setDefaultReadOnly(true)` or query hint `org.hibernate.readOnly`: no snapshot, no dirty checking → half memory, less GC, faster flush. Spring `@Transactional(readOnly=true)` does the same.
- DTO projection for read-only flows (see `fetching.md`).
- **Batch jobs:** flush + clear periodically, commit per chunk (no long transactions):
```java
for (int i = 0; i < entityCount; i++) {
    if (i > 0 && i % batchSize == 0) {
        em.flush();
        em.clear();                 // evict entities, free snapshots
        tx.commit(); tx.begin();    // release locks
    }
    em.persist(new Post("Post " + i));
}
```

### Bytecode enhancement
Hibernate 5+ can inject change tracking at build time (`hibernate-enhance-maven-plugin`, `enableDirtyTracking=true`): setters call `$$_hibernate_trackChange("title")`; at flush Hibernate asks only for changed properties. Enhance at build time, not runtime (testable, faster startup). Benchmark: up to ~50 entities both mechanisms are equal and negligible vs one DB query. Snapshots are still stored (for 2LC), so keep the context small anyway.

## Hidden work example (addendum)
```java
@Transactional
public void renamePost(Long id, String title) {
    Post post = postRepository.findById(id).orElseThrow();  // SELECT + snapshot
    List<Tag> tags = tagRepository.findAll();               // 500 managed tags, 500 snapshots
    post.setTitle(title);
} // commit → flush → dirty checking scans 501 entities to find 1 change
```
Fix: fetch tags as DTO or read-only if only for display.

## Checklist
- Read-only services use `@Transactional(readOnly = true)`.
- Batch jobs use `flush()` + `clear()` per chunk.
- Native queries reading just-written data are verified (JPA AUTO handles it; Session API doesn't).
- Don't rely on `persist`/`remove` call order with unique constraints.
