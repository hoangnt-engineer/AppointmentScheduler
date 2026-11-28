# Data Model: Unified Service Scheduler

**Date**: 2026-11-28  
**Storage**: PostgreSQL 16 (Flyway migrations)

## Conventions

- Primary keys: `BIGSERIAL` or UUID (pick one in implementation; document in SDD).
- Times: `start_at`, `end_at` as `TIMESTAMPTZ` (UTC storage); API uses offset-bearing ISO-8601.
- Intervals: half-open `[start_at, end_at)`.
- Status: appointment `status` = `CONFIRMED` for baseline (room for future states).

## Entities

### dealership

| Column | Type | Notes |
|--------|------|--------|
| id | PK | |
| name | text | |
| timezone | varchar | IANA id for display rules (future) |

### customer

| Column | Type | Notes |
|--------|------|--------|
| id | PK | |
| external_id | varchar | Optional; maps to JWT `sub` fallback |
| display_name | text | |

### vehicle

| Column | Type | Notes |
|--------|------|--------|
| id | PK | |
| customer_id | FK → customer | |
| dealership_id | FK → dealership | |
| vin | varchar | unique per business rules |

### skill

| Column | Type | Notes |
|--------|------|--------|
| id | PK | |
| code | varchar | unique |

### service_type

| Column | Type | Notes |
|--------|------|--------|
| id | PK | |
| dealership_id | FK | |
| code | varchar | |
| duration_minutes | int | > 0 |

### service_type_skill (required skills)

| Column | Type | Notes |
|--------|------|--------|
| service_type_id | PK, FK | |
| skill_id | PK, FK | |

### technician

| Column | Type | Notes |
|--------|------|--------|
| id | PK | |
| dealership_id | FK | |

### technician_skill

| Column | Type | Notes |
|--------|------|--------|
| technician_id | PK, FK | |
| skill_id | PK, FK | |

### service_bay

| Column | Type | Notes |
|--------|------|--------|
| id | PK | |
| dealership_id | FK | |
| code | varchar | |

### bay_service_type (supported types)

| Column | Type | Notes |
|--------|------|--------|
| service_bay_id | PK, FK | |
| service_type_id | PK, FK | |

### appointment

| Column | Type | Notes |
|--------|------|--------|
| id | PK | |
| customer_id | FK | |
| vehicle_id | FK | |
| dealership_id | FK | |
| service_type_id | FK | |
| technician_id | FK | |
| service_bay_id | FK | |
| start_at | timestamptz | |
| end_at | timestamptz | |
| status | varchar | `CONFIRMED` |
| created_at | timestamptz | audit |

## Relationships

```text
dealership 1─* vehicle, technician, service_bay, service_type
customer 1─* vehicle
service_type *─* skill via service_type_skill
technician *─* skill via technician_skill
service_bay *─* service_type via bay_service_type
appointment → customer, vehicle, dealership, service_type, technician, service_bay
```

## Validation rules (application)

- Vehicle.dealership_id must match booking dealership_id.
- Technician and bay belong to dealership; technician has all service_type skills; bay supports service_type.
- No overlapping `CONFIRMED` appointments on same technician_id or service_bay_id (half-open).

## Indexes

- `appointment (technician_id, start_at, end_at)`
- `appointment (service_bay_id, start_at, end_at)`
- FK indexes as needed for joins in availability search

## Overlap query (appointment)

For technician `t` and interval `[s, e)`:

```sql
EXISTS (
  SELECT 1 FROM appointment a
  WHERE a.technician_id = :t
    AND a.status = 'CONFIRMED'
    AND a.start_at < :e AND a.end_at > :s
)
```

Same pattern for `service_bay_id`.

## Seed minimum (spec)

One dealership; ≥2 technicians; ≥2 bays; ≥2 service types (one skill-gated); customers and vehicles linked.