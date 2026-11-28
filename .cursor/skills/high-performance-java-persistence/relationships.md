# Relationships (Part II, ch. 10)

Principle: in the DB the FK lives on the child and relationships are unidirectional. The efficient mapping lets the **child** own the FK. Making the parent "manage the child list" usually forces Hibernate to run extra SQL to compensate.

| DB relationship | Representation | JPA |
|---|---|---|
| one-to-many | FK column in child table | `@ManyToOne` (child), `@OneToMany` (parent) |
| one-to-one | unique FK, or shared PK | `@OneToOne` |
| many-to-many | join table, both sides parents | `@ManyToMany` |

**Collection warning:** a collection ties the parent to a query fetching all children; sensitive to child count and child column count. Defer mapping a collection until you know the cardinality; a separate query (DTO, filter, pagination) is often more flexible.

## @ManyToOne — best mapping
```java
@Entity class PostComment {
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "post_id")
    private Post post;
}
// INSERT INTO post_comment (post_id, review, id) VALUES (1, 'Good', 2)
// setPost(null) on flush: UPDATE post_comment SET post_id = NULL, review = 'Good' WHERE id = 2
```
Direct DML, exactly how the DB works. Always `fetch = LAZY`.

## @OneToMany bidirectional (use when a collection is needed)
```java
@Entity class Post {
    @OneToMany(mappedBy = "post", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PostComment> comments = new ArrayList<>();

    public void addComment(PostComment c)    { comments.add(c);    c.setPost(this); }
    public void removeComment(PostComment c) { comments.remove(c); c.setPost(null); }
}
```
- `mappedBy` = child's `@ManyToOne` owns the FK; the parent collection is for navigation only.
- **Helper methods syncing both sides are mandatory** or memory and DB diverge.
- Persist Post with 3 comments = 1 INSERT post + 3 INSERT comment. Removing a comment = exactly 1 `DELETE FROM post_comment WHERE id=?`.

### equals / hashCode for child entities
`remove(child)` needs a correct `equals`, esp. with detached/merged objects.
- Default `Object` identity: only right for the same instance.
- **Only comparing `id` is wrong:** null before persist, set after → `hashCode` changes, `HashSet` "loses" the element (`contains` false).
- Right: business key, or the author's approach:
```java
public boolean equals(Object o) {
    if (this == o) return true;
    if (!(o instanceof PostComment)) return false;
    return id != null && id.equals(((PostComment) o).id);
}
public int hashCode() { return 31; } // constant: stable across entity states
```
All elements share one bucket but managed collections should be small.

## @OneToMany unidirectional — the traps
- **`List` without `@JoinColumn`:** Hibernate creates join table `post_post_comment` (two FKs, two indexes). Persist post + 3 comments = 1 + 3 + 3 extra INSERTs into the join table. Removing the first comment from the `List`:
```sql
DELETE FROM post_post_comment WHERE Post_id = 1          -- deletes ALL links
INSERT INTO post_post_comment (Post_id, comments_id) VALUES (1, 3)
INSERT INTO post_post_comment (Post_id, comments_id) VALUES (1, 4)  -- re-insert the rest
DELETE FROM post_comment WHERE id = 2
```
A `List` without an order column is a "bag"; Hibernate can't identify elements, so deletes all and re-inserts. Reads also need a 3-table join.
- **Add `@OrderColumn`:** join table gets `entry` position column. Removing the last element = 1 `DELETE ... WHERE Post_id=1 AND entry=2`; removing the first = delete last row + `UPDATE` shifting all others (cost grows nearer the head). Don't confuse `@OrderColumn` (order stored in DB) with `@OrderBy` (just `ORDER BY` in query).
- **`@OneToMany` + `@JoinColumn` (no join table):**
```sql
INSERT INTO post_comment (review, id) VALUES ('Good', 2) -- no post_id yet
INSERT INTO post_comment (review, id) VALUES ('Nice', 3)
UPDATE post_comment SET post_id = 1 WHERE id = 2          -- redundant UPDATE
UPDATE post_comment SET post_id = 1 WHERE id = 3
```
Parent drives the child FK → extra writes; removing a child = `UPDATE ... SET post_id = NULL` then `DELETE`.
- **`Set`:** needs business-key `equals/hashCode`; removal is one `DELETE` on the join table — better than `List`, still worse than bidirectional.

## @ElementCollection
Set of basics/embeddables in a child table, lifecycle bound to parent (like unidirectional `@OneToMany` with `ALL` + `orphanRemoval`).
- `List`: removing the first element → `DELETE ... WHERE post_id=1` then re-insert all.
- `Set`: one `DELETE ... WHERE post_id=? AND comments=?`.
- Better: turn it into an entity with `@ManyToOne` so you can delete without loading the collection through the parent.

## @OneToOne
**Best: shared PK with `@MapsId`:**
```java
@Entity class PostDetails {
    @Id private Long id;
    @OneToOne(fetch = FetchType.LAZY) @MapsId
    private Post post; // post_details.id is both PK and FK to post.id
}
```
- One indexed column instead of two.
- Knowing Post's id = knowing PostDetails' id: `em.find(PostDetails.class, post.getId())`, no JPQL, 2LC-cacheable (otherwise you need query cache).

**Pitfall — bidirectional: LAZY on the parent side has no effect.** `post` has no column pointing to `post_details`; to decide null vs proxy Hibernate must query the child table. Loading a Post always adds a `SELECT` for PostDetails even with `LAZY` and `optional=false`; 100 Posts = 100 extra SELECTs. Avoid: unidirectional `@OneToOne` (child side only), or bytecode enhancement with `@LazyToOne(NO_PROXY)` (when the child doesn't use `@MapsId`). Author usually picks unidirectional.

## @ManyToMany
- `List`: removing one tag → `DELETE FROM post_tag WHERE post_id=1` then re-insert the rest. **Set:** single `DELETE FROM post_tag WHERE post_id=? AND tag_id=?`. **Always use `Set`.**
- Bidirectional: one owning side (`@JoinTable`), the other `mappedBy`; helper methods on the more-used entity.
- **Pitfall:** `cascade REMOVE`/`ALL` on `@ManyToMany`: deleting one Post deletes a Tag shared with other Posts (FK error or data loss). Use only `cascade = {PERSIST, MERGE}`.

### Replace @ManyToMany with a join-table entity
```java
@Embeddable class PostTagId implements Serializable { Long postId; Long tagId; /* equals, hashCode */ }

@Entity class PostTag {
    @EmbeddedId PostTagId id;
    @ManyToOne @MapsId("postId") Post post;
    @ManyToOne @MapsId("tagId")  Tag tag;
    LocalDateTime createdOn; // extra column @ManyToMany can't have
}
```
Post and Tag each get `@OneToMany(mappedBy, cascade=ALL, orphanRemoval=true)`. Delete = one `DELETE` by composite key. Use when the join table needs columns such as `created_on`, `created_by`.

## Summary
| Mapping | Verdict |
|---|---|
| `@ManyToOne` | best |
| `@OneToMany(mappedBy)` + helpers | good when few children |
| `@OneToOne` + `@MapsId`, unidirectional | best for one-to-one |
| `@ManyToMany` with `Set`, or join entity | acceptable |
| unidirectional `@OneToMany` (all forms) | redundant statements or delete-reinsert |
| `List` for `@ManyToMany`, `@ElementCollection` | delete all, re-insert |
| bidirectional `@OneToOne`, LAZY on parent | always extra SELECT |

## Mapping decision tree (addendum)
- one-to-many, parent doesn't need children → only `@ManyToOne LAZY` on the child; parent needs few children → `@ManyToOne` + `@OneToMany(mappedBy)` + helpers; very many children → `@ManyToOne` + separate paginated query.
- one-to-one → unidirectional `@OneToOne @MapsId` on child.
- many-to-many → no extra columns: `@ManyToMany` with `Set`, `cascade` PERSIST/MERGE; extra columns: join-table entity + two `@ManyToOne`.

**Aggregates (DDD):** map collections only inside an aggregate (Order → OrderLine). Between aggregates (Order ↔ Customer) keep just the id or `@ManyToOne LAZY`, no cascade — clear transaction boundaries, no whole-graph loading, easy service split later.

## Detecting poor mappings
- Hypersistence Optimizer/review: no unidirectional `@OneToMany`, no `List` in `@ManyToMany`, no cascade REMOVE on `@ManyToMany`.
- Every `@ManyToOne` and `@OneToOne` has `fetch = LAZY`.
- Correct `equals/hashCode` (business key or id + constant hash).
- SQL-count tests for adding and removing children.
