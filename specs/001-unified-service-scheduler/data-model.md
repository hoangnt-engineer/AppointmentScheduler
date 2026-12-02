# Data Model: Unified Service Scheduler

**Date**: 2026-11-28 (revised 2026-11-29)  
**Storage**: PostgreSQL 16 · **Flyway** versioned migrations (no Hibernate `ddl-auto` in any environment)

**Related:** [spec.md](./spec.md) (entities & FRs), [plan.md](./plan.md) (booking transaction, grill defaults), [research.md](./research.md).

**Role**: implementation data-model guide and assumption sink for schema decisions. Not a Keyloop normative requirement. `spec.md` is normative for behavior; `plan.md` is normative for implementation. `FR-024`/`FR-025` (shop hours, turnover) are P2 repository extensions, not Keyloop-gating at `T056`.

## Design principles

1. **Database owns integrity** — `NOT NULL`, `UNIQUE`, `FK`, and `CHECK` constraints express invariants the app must not be alone in enforcing (concurrent writers, bad seed, future bugs). Per assessment scope, **overlap prevention stays in the locked transaction** (FR-009a); PostgreSQL exclusion constraints are **not** used.
2. **Stable surrogate keys** — **`UUID`** primary keys on all tables; new rows default `gen_random_uuid()`. **Demo seed** uses **fixed UUID constants** (README + `DemoIds`) so cURL, tests, and JWT line up. FR-001a auto-assign tie-break: **`ORDER BY id ASC`** on technician then service_bay (PostgreSQL UUID sort order).
3. **UTC everywhere** — `TIMESTAMPTZ` for instants; API ISO-8601 with offset; **shop hours** evaluated by converting to `dealership.timezone` (FR-024).
4. **Half-open appointments** — `[start_at, end_at)` with `CHECK (end_at > start_at)`; overlap predicate `start_at < :other_end AND end_at > :other_start`.
5. **Read patterns** — availability scans by `dealership_id`; overlap checks filter `status = 'CONFIRMED'`. Index and partial-index accordingly.

## Entity-relationship overview

```mermaid
erDiagram
    dealership ||--o{ vehicle : has
    dealership ||--o{ technician : employs
    dealership ||--o{ service_bay : has
    dealership ||--o{ service_type : offers
    customer ||--o{ vehicle : owns
  service_type }o--o{ skill : requires
    technician }o--o{ skill : holds
    service_bay }o--o{ service_type : supports
    appointment }o--|| customer : for
    appointment }o--|| vehicle : for
    appointment }o--|| dealership : at
    appointment }o--|| service_type : type
    appointment }o--|| technician : assigned
    appointment }o--|| service_bay : uses
```

## Conventions

| Topic | Rule |
|--------|------|
| Primary keys | `UUID PRIMARY KEY DEFAULT gen_random_uuid()` (requires `pgcrypto` or PostgreSQL 13+ built-in) |
| API identifiers | JSON **string**, `format: uuid` (RFC 4122) |
| Names / codes | `VARCHAR(n)` for bounded identifiers; `TEXT` for display names |
| Timestamps | `TIMESTAMPTZ NOT NULL` with `DEFAULT now()` where audit applies |
| FK delete | `ON DELETE RESTRICT` (no cascade deletes on booking graph) |
| Status | `appointment.status` `VARCHAR(32)` — `CHECK (status IN ('CONFIRMED', 'CANCELLED'))`; overlap queries use `CONFIRMED` only (FR-007–009, FR-018) |
| Money | N/A in Scenario A |

## Tables

### dealership

| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| name | TEXT | NOT NULL |
| timezone | VARCHAR(64) | NOT NULL, default `'UTC'` — IANA id; used for **FR-024** opening-hour checks |

### dealership_opening_hours

Weekly local open/close windows per dealership (FR-024).

| Column | Type | Constraints |
|--------|------|-------------|
| dealership_id | UUID | PK, FK → dealership |
| day_of_week | SMALLINT | PK, `CHECK (day_of_week BETWEEN 1 AND 7)` — ISO-8601 **Monday=1 … Sunday=7** |
| opens_at | TIME | NOT NULL — local wall time |
| closes_at | TIME | NOT NULL — local; `CHECK (closes_at > opens_at)` |

**Rule**: Candidate `[start, end)` is valid only if, in `dealership.timezone`, both instants fall on days with a row and `start`/`end` local times lie within `[opens_at, closes_at)` with `end` allowed up to close (entire job inside hours).

### customer

| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| external_id | VARCHAR(64) | NULL, **UNIQUE** — JWT `sub` fallback when it matches seeded customer |
| display_name | TEXT | NOT NULL |
| phone_number | VARCHAR(20) | NULL, **UNIQUE** partial (V6) — SMS/OTP contact; **not** API `customerId` |
| email | VARCHAR(254) | NULL, **UNIQUE** partial (V6) — notifications; **not** API `customerId` |

**JWT (P-2):** claim **`customer_id`** is the customer **`id` UUID string** (party id); phone/email are separate contact attributes synced from DMS/CDP in production.

### vehicle

| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| customer_id | UUID | NOT NULL, FK → customer |
| dealership_id | UUID | NOT NULL, FK → dealership |
| vin | VARCHAR(17) | NOT NULL |

**UNIQUE** `(dealership_id, vin)`.

### skill

| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| code | VARCHAR(64) | NOT NULL, **UNIQUE** |

### service_type

| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| dealership_id | UUID | NOT NULL, FK → dealership |
| code | VARCHAR(64) | NOT NULL |
| duration_minutes | INTEGER | NOT NULL, `CHECK (duration_minutes > 0 AND duration_minutes <= 1440)` |

**UNIQUE** `(dealership_id, code)`.

### service_type_skill

| Column | Type | Constraints |
|--------|------|-------------|
| service_type_id | UUID | PK, FK → service_type |
| skill_id | UUID | PK, FK → skill |

### technician

| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| dealership_id | UUID | NOT NULL, FK → dealership |
| display_name | TEXT | NOT NULL |

Row targets **`SELECT … FOR UPDATE`** during booking (FR-009).

### technician_skill

| Column | Type | Constraints |
|--------|------|-------------|
| technician_id | UUID | PK, FK → technician |
| skill_id | UUID | PK, FK → skill |

### service_bay

| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| dealership_id | UUID | NOT NULL, FK → dealership |
| code | VARCHAR(64) | NOT NULL |

**UNIQUE** `(dealership_id, code)`.

Row targets **`SELECT … FOR UPDATE`** during booking (FR-009).

### bay_service_type

| Column | Type | Constraints |
|--------|------|-------------|
| service_bay_id | UUID | PK, FK → service_bay |
| service_type_id | UUID | PK, FK → service_type |

### booking_idempotency

Stores `Idempotency-Key` outcomes for `POST /appointments` (grill Q7). Optional header; when absent, no row.

| Column | Type | Constraints |
|--------|------|-------------|
| idempotency_key | VARCHAR(128) | PK |
| request_fingerprint | VARCHAR(64) | NOT NULL — lowercase **SHA-256** hex of canonical booking JSON (see below) |
| appointment_id | UUID | NOT NULL, FK → appointment |
| response_body | JSONB | NOT NULL — replay body for duplicate requests |
| created_at | TIMESTAMPTZ | NOT NULL, default `now()` |
| expires_at | TIMESTAMPTZ | NOT NULL — `created_at` + 24h |

**Request fingerprint** (normative for FR-010c “matching request body”):

1. Deserialize the booking JSON body to the same shape as OpenAPI `CreateAppointmentRequest`.
2. Build a JSON object with **exactly** these keys in **lexicographic** order: `customerId`, `dealershipId`, `serviceTypeId`, `serviceBayId`, `startTime`, `technicianId`, `vehicleId`.
3. Include a key only when the client sent it (absent optional fields are omitted; explicit JSON `null` is included as `null`).
4. Normalize `startTime` to UTC **ISO-8601** instant string (same form used in API examples).
5. Serialize to compact UTF-8 JSON (no insignificant whitespace) and compute **SHA-256**; store as **64-character lowercase hex** in `request_fingerprint`.

**UNIQUE** `(idempotency_key)`. Purge expired rows by scheduled job or lazy delete on lookup (document in SDD). Rows exist **only** for successful **201** bookings (never for **409** / validation failures).

### appointment

| Column | Type | Constraints |
|--------|------|-------------|
| id | UUID | PK |
| customer_id | UUID | NOT NULL, FK → customer |
| vehicle_id | UUID | NOT NULL, FK → vehicle |
| dealership_id | UUID | NOT NULL, FK → dealership |
| service_type_id | UUID | NOT NULL, FK → service_type |
| technician_id | UUID | NOT NULL, FK → technician |
| service_bay_id | UUID | NOT NULL, FK → service_bay |
| start_at | TIMESTAMPTZ | NOT NULL |
| end_at | TIMESTAMPTZ | NOT NULL |
| status | VARCHAR(32) | NOT NULL, default `'CONFIRMED'`, `CHECK (status IN ('CONFIRMED', 'CANCELLED'))` |
| created_at | TIMESTAMPTZ | NOT NULL, default `now()` |

**Interval:** `CHECK (end_at > start_at)`.

**Denormalized `dealership_id`:** duplicated from `vehicle` / resources for filter-by-dealership on overlap and reporting without extra joins; application MUST ensure `vehicle.dealership_id = appointment.dealership_id` and technician/bay belong to same dealership (enforced in use case + integration tests).

## Application invariants (not all expressible as single-table CHECK)

| Rule | Enforcement |
|------|-------------|
| Vehicle.dealership_id = booking dealership | App validation on book |
| Technician has **all** `service_type_skill` rows for the service type | App + availability SQL |
| Bay linked in `bay_service_type` for the service type | App + availability SQL |
| No overlapping **CONFIRMED** rows per technician or bay | Locked TX + overlap query before insert (FR-007–009) |
| `end_at` = `start_at` + service type duration | App on book |

## Access patterns → indexes

| Pattern | Suggested index |
|---------|-----------------|
| Overlap on technician | `idx_appointment_tech_confirmed` on `(technician_id, start_at, end_at)` **WHERE status = 'CONFIRMED'` |
| Overlap on bay | `idx_appointment_bay_confirmed` on `(service_bay_id, start_at, end_at)` **WHERE status = 'CONFIRMED'` |
| Customer appointment list (FR-023) | `idx_appointment_customer_start` on `(customer_id, start_at)` — **V5** |
| Availability window by dealership | `idx_appointment_dealership_confirmed_start` on `(dealership_id, start_at, end_at)` **WHERE CONFIRMED** — **V5** |
| Dealership-scoped resource lists | `idx_technician_dealership_id`, `idx_service_bay_dealership_id`, `idx_service_type_dealership_id` |
| Vehicle lookup by id | PK sufficient (`findById` on book path) |
| Skill / bridge lookups | PK on junction tables; FK indexes on `technician_skill(skill_id)` if filtering “all techs with skill X” by dealership |

### Gap review vs current solution (excluding UUID debates)

| Topic | Valid for this codebase? | Action |
|--------|---------------------------|--------|
| Index: customer list | **Yes** — `findByCustomerIdOrderByStartAtAsc` / status variant | **V5** index |
| Index: dealership calendar read | **Yes** — `findConfirmedIntervalsByDealershipOverlapping` | **V5** partial index |
| `appointment.dealership_id` / `customer_id` denorm | **Yes** — documented; app + ITs enforce dealer match | **Keep** (3NF trade-off) |
| V4 EXCLUDE vs FR-025 turnover | **Valid gap when `turnover-minutes > 0`** — DB blocks raw overlap only; app enforces turnover | **No schema change** — Keyloop default turnover **0**; shop profile relies on **app overlap SQL** (authoritative). Do not treat V4 as turnover-aware. |
| `end_at + make_interval` in predicates | **Valid** — limits pure index-only plans on `end_at`; acceptable at dealer scale | **Defer** `blocked_until` column until measured need |
| Composite FK (tech/bay dealership = appointment) | **Valid in enterprise** — not required when single Spring service owns writes | **Defer** — covered by `BookAppointmentService` validation |
| `vehicle(customer_id)` index | **Low value now** — no list-by-customer on vehicle | **Defer** |
| Partitioning / read replicas | **Valid at national scale** | **Out of scope** — stateless API + dealer-scoped queries suffice for assessment |
| Audit columns (`updated_at`, cancel reason) | **Product** — not Scenario A | **Defer** (US6 uses status only) |

UUID PKs are 16-byte fixed width — acceptable for btree FK indexes at assessment scale.

Partial indexes keep overlap probes smaller as cancelled/future statuses are added later.

### Overlap query (canonical)

Technician `t`, interval `[s, e)`:

```sql
SELECT EXISTS (
  SELECT 1
  FROM appointment a
  WHERE a.technician_id = :t
    AND a.status = 'CONFIRMED'
    AND a.start_at < :e
    AND a.end_at > :s
);
```

Identical pattern for `service_bay_id`.

**FR-025 turnover:** Replace `:e` with `end + turnover` when testing whether a **new** interval can start after an existing CONFIRMED row (same predicate shape, extended bound).

**Note:** B-tree + predicate above is sufficient for assessment data volume. `tstzrange` GiST/exclusion (see high-performance-java-persistence) is **out of scope** per FR-009a.

## Pessimistic locking (booking)

Within one transaction, after pair resolution:

1. `SELECT * FROM technician WHERE id = :tid FOR UPDATE` (skip locked **not** used — wait or timeout).
2. `SELECT * FROM service_bay WHERE id = :bid FOR UPDATE` — acquire in **ascending `id` order** (UUID byte order) when both locks needed.
3. Overlap queries on `appointment` for technician and bay.
4. `INSERT INTO appointment …`.

Set session/transaction `lock_timeout` (e.g. 5s) per [plan.md](./plan.md).

## Flyway layout (target)

| Migration | Content |
|-----------|---------|
| `V1__schema.sql` | `CREATE EXTENSION IF NOT EXISTS pgcrypto`; tables, constraints, indexes |
| `V2__demo_seed.sql` | Frozen narrative data; **fixed UUIDs** (see below) |
| `V3__opening_hours.sql` | `dealership_opening_hours` for demo dealership (e.g. Mon–Fri 08:00–17:00 local) |
| `V4__resource_exclusion_constraints.sql` | Optional GiST `EXCLUDE` on CONFIRMED intervals (defense in depth; turnover-agnostic) |
| `V5__query_path_indexes.sql` | Customer list + dealership availability window indexes |

Optional: `R__views.sql` only if needed — avoid for baseline.

## Demo seed targets (grill 2026-11-29)

Single dealership; ≥2 technicians; ≥2 bays; ≥2 service types (one **skill-gated**); customers and vehicles. Implementation ships a **README Demo UUIDs** table and test `DemoIds` constants aligned with this migration.

Use a dedicated namespace so ids sort predictably for FR-001a demos (last byte group incremented):

| Entity | Example UUID | Notes |
|--------|----------------|--------|
| dealership | `550e8400-e29b-41d4-a716-446655440010` | |
| customer (JWT) | `550e8400-e29b-41d4-a716-446655440021` | `mockJwt` `customer_id` |
| customer | `550e8400-e29b-41d4-a716-446655440022` | |
| vehicle | `550e8400-e29b-41d4-a716-446655440031` | links customer 1, dealership |
| service_type (oil) | `550e8400-e29b-41d4-a716-446655440041` | short duration |
| service_type (diesel) | `550e8400-e29b-41d4-a716-446655440042` | rare skill |
| technician | `…440051`, `…440052` | `440051` &lt; `440052` for auto-assign |
| service_bay | `…440061`, `…440062` | |

Assign technician/bay UUIDs so **`ORDER BY id`** matches the intended demo tie-break narrative.

## JPA / persistence mapping notes

For implementers ([jpa-persistence.mdc](../../../.cursor/rules/jpa-persistence.mdc)):

- One `@Entity` per table; **no** unidirectional `@OneToMany` collections on aggregates.
- Id type `java.util.UUID`; column `uuid`; new entities `@Generated` / `GenerationType.UUID` (or DB default).
- Demo seed rows: **explicit ids** in SQL (`INSERT … VALUES ('550e8400-…', …)`).
- All `@ManyToOne` **`LAZY`**; use DTO projections for availability reads (avoid loading full graphs).
- `open-in-view=false`.
- `appointment` mapping: no optimistic `@Version` required for booking path (pessimistic locks on technician/bay rows).
- Prefer native SQL or jOOQ for heavy availability scans if JPA generates poor SQL; keep overlap SQL identical to this doc.

## Extensibility (document in SDD, not in schema yet)

| Future | Approach |
|--------|----------|
| `COMPLETED`, `CHECKED_IN`, … | Widen `CHECK` when shop-floor lifecycle is added; partial indexes remain `WHERE status = 'CONFIRMED'` |
| Cancel (US6) | Set `status = 'CANCELLED'`; row retained; overlap queries ignore non-`CONFIRMED` |
| Reschedule (US7) | Update `start_at`, `end_at`, optional `technician_id` / `service_bay_id` under same TX rules as insert |
| Turnover buffers | FR-025 extends effective busy interval in `SchedulingPolicy` |
| Exclusion constraints | Optional hardening; not required by spec |

## Seed minimum (spec)

One dealership; ≥2 technicians; ≥2 bays; ≥2 service types (one skill-gated); customers and vehicles linked — satisfied by `V2__demo_seed.sql` and constants above.