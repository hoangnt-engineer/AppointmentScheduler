# Inheritance (Part II, ch. 11)

The relational model has no inheritance, so it is emulated. Each strategy trades read speed, write speed and data integrity. Book example: `Board` has many `Topic`; `Topic` is the base of `Post` (`content`) and `Announcement` (`validUntil`); `TopicStatistics` is `@OneToOne @MapsId` to `Topic`.

## SINGLE_TABLE (default)
One `topic` table with all columns of all subclasses + discriminator `DTYPE`.
```sql
INSERT INTO topic (board_id, createdOn, owner, title, content, DTYPE, id)
VALUES (1, ..., 'John', 'Inheritance', 'Best practices', 'Post', 2)
-- polymorphic query: one SELECT, no JOIN
SELECT t.*, t.DTYPE FROM topic t WHERE t.board_id = 1
```
- Fastest read and write: 1 INSERT, no join for polymorphic queries.
- **Pitfall:** subclass columns must be nullable (an `Announcement` row has no `content`) → no `NOT NULL`. Compensate in the DB:
```sql
ALTER TABLE topic ADD CONSTRAINT post_content_check CHECK (
  CASE WHEN DTYPE = 'Post' THEN CASE WHEN content IS NOT NULL THEN 1 ELSE 0 END
  ELSE 1 END = 1)
```
MySQL before 8.0.16 ignores `CHECK`: use `BEFORE INSERT`/`BEFORE UPDATE` triggers with `SIGNAL SQLSTATE '45000'`. Bean Validation `@NotNull` helps in the app but only the DB stops every writer.

## JOINED
One table per class; child PK is also FK to parent.
```sql
INSERT INTO topic (board_id, createdOn, owner, title, id) VALUES (...)
INSERT INTO post (content, id) VALUES ('Best practices', 2)  -- 2 INSERTs per entity
-- polymorphic: LEFT JOIN every subclass table
SELECT t.*, p.content, a.validUntil,
  CASE WHEN p.id IS NOT NULL THEN 1 WHEN a.id IS NOT NULL THEN 2
       WHEN t.id IS NOT NULL THEN 0 END AS clazz_
FROM topic t
LEFT OUTER JOIN post p ON t.id = p.id
LEFT OUTER JOIN announcement a ON t.id = a.id
WHERE t.board_id = 1
```
- Pro: subclass columns can be `NOT NULL`. Con: 2 writes per entity, more index memory (PK in parent and child), N subclasses = N joins, harder plans.
- Consider with many subclasses and few polymorphic queries. Polymorphic `@ManyToOne` is fine (returns at most one row).

## TABLE_PER_CLASS
One table per concrete class with all columns (including inherited), no FK between them.
```sql
SELECT ... FROM (
  SELECT id, title, ..., CAST(NULL AS varchar) AS content, NULL AS validUntil, 0 AS clazz_ FROM topic
  UNION ALL SELECT id, title, ..., content, NULL, 1 FROM post
  UNION ALL SELECT id, title, ..., NULL, validUntil, 2 FROM announcement
) t WHERE t.board_id = 1
```
- 1 INSERT (faster than JOINED); **worst polymorphic reads**, worse with more subclasses.
- **Cannot use IDENTITY**: ids must be unique across tables or polymorphic associations get confused.

## @MappedSuperclass
Base class isn't an entity, only shares properties; no base table. 1 INSERT, reads from one table. But no polymorphic query (`from Topic`) and no polymorphic association (`Board` can't have `List<Topic>`); `TopicStatistics` must split into `PostStatistics`, `AnnouncementStatistics`.

| Strategy | Write | Polymorphic read | Subclass NOT NULL | Use when |
|---|---|---|---|---|
| SINGLE_TABLE | 1 INSERT | 1 table | needs CHECK/trigger | default, few subclasses |
| JOINED | 2 INSERT | N JOIN | yes | many subclasses, few polymorphic queries |
| TABLE_PER_CLASS | 1 INSERT | UNION ALL | yes | rarely; `@MappedSuperclass` usually better |
| @MappedSuperclass | 1 INSERT | none | yes | only sharing properties |

Inheritance is for changing behavior; to share data use composition. Use inheritance sparingly.

## Decision (addendum)
Polymorphic query/association needed? No → `@MappedSuperclass`. Yes → few subclasses or few required own columns → `SINGLE_TABLE` + CHECK; many subclasses with many required columns → `JOINED`.
Often-overlooked alternative: no JPA inheritance; a `type` column plus a `jsonb` column for subclass-specific attributes when they change often and are rarely queried (cost: lose column-level constraints).
