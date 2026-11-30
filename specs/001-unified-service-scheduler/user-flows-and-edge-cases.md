# User flows and edge cases — Unified Service Scheduler

**Feature**: `001-unified-service-scheduler` · **Spec**: [spec.md](./spec.md) · **API**: [contracts/openapi.yaml](./contracts/openapi.yaml) · **Quickstart**: [quickstart.md](./quickstart.md) · **Tasks / traceability**: [user-flows-and-task-traceability.md](./user-flows-and-task-traceability.md)

This document is the **full catalog** of integrator/customer journeys and edge-case behavior. **Keyloop Scenario A** gates **US1–US3** only; **US6/US7** and discovery APIs are product scope unless noted.

---

## Business reality check (dealership ops vs this spec)

| Real workshop issue | Covered in flows? | Notes |
|---------------------|-------------------|--------|
| Double-book same **technician** or **bay** | Yes | F2, FC-1; half-open overlap |
| Job needs **qualified tech** + **right bay** whole job | Yes | F1, F2, B1–B4 |
| Customer picks time, shop assigns resources | Yes | F2-A auto-assign; F1 shows pair |
| **Stale slot** after browsing | Yes | F2-15, F1→F2 race |
| **Cancel** frees bay for another booking | Yes | F4, F4-5 |
| **Reschedule** without new id | Yes | F5 |
| **Handover / cleanup** between jobs (15–30 min) | Yes | FR-025, F1-10, Phase 13 T102; default 15m; `turnover=0` for adjacent demo |
| **Opening hours**, shifts, holidays | Partial | FR-024 weekly hours (T099–T101); no public-holiday table yet |
| **Walk-in** or phone block not in system | No | Only CONFIRMED rows block capacity |
| **No-show**, check-in, in bay, complete | No | Lifecycle is CONFIRMED/CANCELLED only |
| **Multi-job** visit (oil + MOT same day) | No | One service type per appointment |
| **Parts / duration overrun** | No | Duration fixed from catalog |
| **Who is customer** on anonymous book | Documented | F2-11 + [production-hardening.md](../../docs/production-hardening.md) |
| **Display time** vs **UTC** API | Integrator burden | quickstart UTC; dealer `timeZone` in F0 helps label only |
| Pick **favorite advisor** / workload fairness | No | Tie-break is lowest UUID, not business rule |
| **Advisor** changes appointment on behalf of customer | No | US5/backlog; no service-advisor actor |

**Primary journey vs shop floor**: Integrator path `F0 → F1 → F2` matches digital booking. Shop still runs on phone/walk-in unless those events become CONFIRMED rows (out of scope).

---

## Actors

| Actor | Goal | Typical access |
|--------|------|----------------|
| **Customer / driver** | Book, change, or cancel own service slot | Anonymous or JWT (`customer_id` claim) |
| **Integrator** | Stable REST integration, idempotency, OpenAPI | API keys implied at gateway (deferred); Bearer optional |
| **Reviewer (Keyloop)** | Clone, run, test Scenario A | README, `./gradlew test`, cURL |
| **Manager (deferred US5)** | CRUD tech/bay/catalog | Admin APIs — **not** baseline |

---

## Appointment lifecycle (states)

```text
                    ┌──────────────┐
         book 201   │  CONFIRMED  │◄── reschedule 200 (still CONFIRMED)
                    └──────┬───────┘
                           │ cancel 200
                           ▼
                    ┌──────────────┐
                    │  CANCELLED   │  terminal (no shop-floor IN_PROGRESS etc. in baseline)
                    └──────────────┘
```

| State | Participates in overlap checks? | Reschedule allowed? | Cancel allowed? |
|--------|----------------------------------|---------------------|-----------------|
| **CONFIRMED** | Yes (tech + bay) | Yes | Yes (first time → CANCELLED) |
| **CANCELLED** | No | No (**409** `APPOINTMENT_NOT_CONFIRMABLE`) | Yes (idempotent **200**, unchanged body) |

Interval semantics: **`[start, end)`** — start inclusive, end exclusive. **Adjacent** bookings (first `end` = second `start`) **do not** overlap.

---

## Flow catalog (runtime order)

### F0 — Discover dealership and catalog (optional, P3)

**Maps**: FR-021, FR-022 · **Tasks**: T087–T088 · **Quickstart**: (optional scenario 10 when documented)

```text
GET /dealerships/{dealershipId}           → 200 profile | 404
GET /dealerships/{dealershipId}/service-types → 200 list | 404
```

**Happy path**: Integrator resolves `dealershipId` and `serviceTypeId` without hard-coding README UUIDs.

**Edge cases**

| # | Condition | Expected |
|---|-----------|----------|
| F0-1 | Unknown `dealershipId` | **404** |
| F0-2 | Dealership exists, empty catalog (seed) | **200** with empty or seeded `serviceTypes` |
| F0-3 | Anonymous or JWT | Both allowed (read-only) |

---

### F1 — Browse slots (US2, P1)

**Maps**: FR-010, FR-010b · **Tasks**: T042–T049

**1a — Range slot list**

```text
GET /dealerships/{id}/availability?serviceTypeId=&from=&to=
→ 200 { slots: [{ startTime, endTime, technicianId, serviceBayId }, ...] }
```

**1b — Single-slot check**

```text
GET /dealerships/{id}/availability/check?serviceTypeId=&startTime=
→ 200 { bookable, startTime?, endTime?, technicianId?, serviceBayId? }
```

**Happy path**

1. Resources free for **full** `[start, end)` where `end = start + serviceType.duration`.
2. At least one **eligible** technician–bay pair at dealership (skills + bay support).
3. Range response includes only starts with a pair; each slot shows the **same auto-assign pair** as booking would use (lowest `technicianId`, then `serviceBayId`).

**Edge cases**

| # | Condition | Expected |
|---|-----------|----------|
| F1-1 | No qualified technician for full interval | Slot omitted from range / `bookable: false` |
| F1-2 | No suitable bay for full interval | Same as F1-1 |
| F1-3 | Tech free, bay busy (interior overlap) | Not bookable |
| F1-4 | Bay free, tech busy | Not bookable |
| F1-5 | Range span **> 31 days** | **400** stable code (e.g. `RANGE_TOO_WIDE`) |
| F1-6 | Invalid/missing query params | **400** |
| F1-7 | `from` after `to` | **400** |
| F1-8 | Service duration spans multiple hours | `endTime` reflects duration; overlap uses full interval |
| F1-9 | Only **CONFIRMED** appointments block slots (**CANCELLED** ignored) | After cancel (**F4**), slot reappears |
| F1-10 | Turnover buffer after jobs | FR-025 — default 15m; scenario 11; `turnover=0` restores adjacent offers |
| F1-11 | Slot outside dealership open hours | **400** / omit from range — FR-024, T101 |

---

### F2 — Book appointment (US1, P1)

**Maps**: FR-001–009, FR-006a, FR-011a · **Tasks**: T026–T041

```text
POST /api/v1/appointments
  Body: vehicleId, serviceTypeId, dealershipId, startTime
        [, customerId] [, technicianId + serviceBayId together or neither]
  Header: Authorization: Bearer <JWT> (optional)
          Idempotency-Key (optional)
→ 201 AppointmentResponse | 400 | 401 | 409
```

**Happy paths**

| Variant | Client sends | Server behavior |
|---------|--------------|-----------------|
| F2-A | No tech/bay, no JWT, no `customerId` | Auto-assign pair; customer = vehicle’s linked customer |
| F2-B | Both `technicianId` + `serviceBayId` | Book **only** that pair if eligible + free |
| F2-C | Valid JWT; `customer_id` matches vehicle owner | Customer from token |
| F2-D | Optional `customerId` matching vehicle owner | Customer from body |
| F2-E | After F1 check | **Re-validate** under lock; may **409** if slot taken |

**Standard runtime journey (demo / integrator)**

```text
F0 (optional) → F1 range or check → F2 POST → 201
```

**MVP runtime** (implementation may ship US1 before US2):

```text
F2 POST directly (client knows startTime + ids from seed/README)
```

**Edge cases — validation & references**

| # | Condition | HTTP | Notes |
|---|-----------|------|--------|
| F2-1 | Unknown `vehicleId` / `serviceTypeId` / `dealershipId` | **400** | Stable validation code |
| F2-2 | Vehicle not linked to requested **dealership** | **400** | US1 scenario 4 |
| F2-3 | Only `technicianId` **or** only `serviceBayId` | **400** | FR-001c |
| F2-4 | Tech lacks **required skill** for service type | **400** / conflict | US1 #8 |
| F2-5 | Bay does not **support** service type | **400** / conflict | US1 #9 |
| F2-6 | Specified pair ineligible or busy | **409** `BOOKING_CONFLICT` | No substitution (FR-001b) |
| F2-7 | No eligible free pair (auto-assign) | **409** or **400** | No appointment row |

**Edge cases — customer & auth**

| # | Condition | HTTP | Notes |
|---|-----------|------|--------|
| F2-8 | `customerId` ≠ vehicle’s customer | **400** / **403** | FR-006a |
| F2-9 | JWT customer A, vehicle owned by B | **400** / **403** | US1 #12 |
| F2-10 | Malformed / expired Bearer | **401** | Missing header → anonymous |
| F2-11 | Anonymous, no `customerId` | **201** | Customer = vehicle owner |

**Edge cases — intervals & overlap**

| # | Condition | HTTP | Notes |
|---|-----------|------|--------|
| F2-12 | Interior overlap on **same technician** | **409** | FR-007 |
| F2-13 | Interior overlap on **same bay** | **409** | FR-008 |
| F2-14 | **Adjacent** slot on same tech/bay (end = start) | **201** | Allowed |
| F2-15 | Availability was `true`, slot taken before POST | **409** | FR-010a stale check |

**Edge cases — concurrency**

| # | Condition | Outcome | Notes |
|---|-----------|---------|--------|
| F2-16 | Two POSTs **same** `startTime` (auto-assign) | One **201**, one **409** | SC-006, quickstart 4 |
| F2-17 | Two POSTs, different pairs sharing **one technician** | One **201**, one **409** | SC-006 |
| F2-18 | Loser leaves **no partial row** | — | Transaction rollback |
| F2-19 | Lock wait exceeds configured timeout | **503** or **409** per SDD | T079 |

**Edge cases — idempotency (optional header)**

| # | Condition | HTTP | Notes |
|---|-----------|------|--------|
| F2-20 | First POST with `Idempotency-Key` | **201** | Row + idempotency record |
| F2-21 | Retry same key + **same** body within 24h | **201** same `id` | No second appointment |
| F2-22 | Same key, **different** body (e.g. `startTime`) | **400** `IDEMPOTENCY_KEY_REUSED` | quickstart 7 |
| F2-23 | Parallel POSTs **same** key + same body | One appointment row; others **201** replay | FR-010c, T031 |
| F2-24 | Rows older than 24h purged | — | T080 scheduled job |
| F2-25 | POST **409** then retry same key + same body | New booking attempt (no replay of **409** as **201**) | FR-010c persistence timing |

**Edge cases — auto-assign tie-break**

| # | Condition | Outcome |
|---|-----------|---------|
| F2-26 | Multiple eligible free pairs | Lowest `technicianId`, then lowest `serviceBayId` |

---

### F3 — Read appointments (P4 / P3)

**GET by id** (FR-020): `GET /appointments/{id}` · **Tasks**: T065  
**List** (FR-023): `GET /appointments?status=&customerId=` · **Tasks**: T089

**Happy path**: Caller sees appointments they **own** (same rules as cancel — FR-006a / FR-018a).

| # | Condition | Expected |
|---|-----------|----------|
| F3-1 | Own CONFIRMED appointment | **200** |
| F3-2 | Unknown id | **404** |
| F3-3 | Other customer’s appointment (JWT A, appt B) | **403** |
| F3-4 | List with `status=CANCELLED` | Filtered list for resolved customer |
| F3-5 | Anonymous list without scoping | Policy: customer from query must align with vehicle ownership rules — **400** if ambiguous |

---

### F4 — Cancel appointment (US6, P4)

**Maps**: FR-018, FR-018a, FR-018b · **Tasks**: T062–T068, T090–T094

```text
GET /appointments/{id}          (optional verify)
POST /appointments/{id}/cancel  [Idempotency-Key optional]
→ 200 AppointmentResponse (CANCELLED)
```

**Happy path**

```text
F2 book → F4 cancel → F1 or F2 at former interval succeeds
```

**Edge cases**

| # | Condition | HTTP | Notes |
|---|-----------|------|--------|
| F4-1 | CONFIRMED, caller allowed | **200**, status **CANCELLED** | Slot released |
| F4-2 | Unknown id | **404** | |
| F4-3 | Already **CANCELLED** | **200** idempotent, same body | US6 #3 |
| F4-4 | Customer A cancels B’s appt | **403** | US6 #4 |
| F4-5 | After cancel, availability at old time | `bookable: true` or new **201** | SC-007 |
| F4-6 | Cancel replay with `Idempotency-Key` | **200** replay | FR-018b, T094 |
| F4-7 | Concurrent **cancel** + **book** same slot | At most one winner for interval | T093 |

---

### F5 — Reschedule appointment (US7, P4)

**Maps**: FR-019, FR-019a · **Tasks**: T069–T075, T091–T092

```text
POST /appointments/{id}/reschedule
  Body: startTime [, technicianId + serviceBayId together or neither]
→ 200 updated interval, same id, CONFIRMED
```

**Happy path**: New interval free → update `start_at` / `end_at` (and resources if changed); **old** slot becomes available.

**Edge cases**

| # | Condition | HTTP | Notes |
|---|-----------|------|--------|
| F5-1 | New slot free, same rules as F2 | **200** | US7 #1 |
| F5-2 | New interval conflicts with another **CONFIRMED** | **409**; row **unchanged** | FR-019a |
| F5-3 | Only one of tech/bay ids | **400** | FR-001c |
| F5-4 | Status **CANCELLED** | **409** `APPOINTMENT_NOT_CONFIRMABLE` | US7 #4 |
| F5-5 | Overlap query must **exclude self** | Avoid false conflict on same id | T071 |
| F5-6 | Concurrent reschedule + book on new slot | One winner | SC-008, T092 |
| F5-7 | Cross-customer | **403** | Same ownership as F4 |

---

### F6 — Keyloop reviewer journey (US3, P1)

**Maps**: FR-012–017, SC-004 · **Tasks**: T050–T056

```text
Clone → docker compose → ./gradlew test → README cURL → OpenAPI
```

**Happy path**: Clean env → build → tests green (booking, availability, concurrency) → manual quickstart 1–7.

**Edge cases**

| # | Condition | Expected |
|---|-----------|----------|
| F6-1 | No implementation yet | README lists prerequisites; quickstart is acceptance checklist |
| F6-2 | CI (T083) | `./gradlew test` on PR |
| F6-3 | OpenAPI drift (T084) | Contract check fails CI if yaml ≠ running spec |

---

### F7 — Extended OAuth (US4, deferred)

**Tasks**: T095 · **Not Keyloop-gating**

| # | Flow step | Expected |
|---|-----------|----------|
| F7-1 | Valid token, missing scope | **403** |
| F7-2 | Wrong audience | **401** |
| F7-3 | PKCE via Keycloak + Swagger | Token obtained; booking succeeds |

---

### F8 — Resource admin (US5, deferred)

**Tasks**: T096 · **Seed-only in baseline**

| # | Flow step | Expected |
|---|-----------|----------|
| F8-1 | Manager adds bay + eligibility | F1/F2 can assign new bay |
| F8-2 | Deactivate technician | Excluded from new assignments |
| F8-3 | Cross-dealership admin | **403** |

---

### F9 — Platform / external (deferred)

| # | Topic | Behavior |
|---|--------|----------|
| F9-1 | API gateway rate limit | **429** at gateway; doc T098 |
| F9-2 | Turnover buffer | FR-025 / T102; gateway doc T098 |

---

## Cross-cutting edge case index

Grouped for test planning (maps to **tasks.md** and **quickstart**).

### A. Time and intervals

| ID | Edge case | Primary flow | Spec / FR | Quickstart / test |
|----|-----------|--------------|-----------|-------------------|
| A1 | Half-open `[start, end)` | F2, F1 | FR-007–008 | T023 |
| A2 | Adjacent allowed | F2 | Edge cases | T077 |
| A3 | Interior overlap rejected | F2, F5 | FR-007–008 | T029 |
| A4 | Multi-hour duration | F1, F2 | FR-002 | — |
| A5 | Range > 31 days | F1 | Decisions P-3 | Scenario 6 |
| A6 | UTC instants | All | plan | quickstart header |

### B. Eligibility (technician & bay)

| ID | Edge case | Flow | Test |
|----|-----------|------|------|
| B1 | All skills required | F2 | T078 |
| B2 | Bay must support service type | F2 | T078 |
| B3 | Wrong dealership on vehicle | F2 | T078 |
| B4 | No pair exists | F1, F2 | US1 #2, US2 #2–3 |

### C. Assignment rules

| ID | Edge case | Flow | FR |
|----|-----------|------|-----|
| C1 | Auto-assign tie-break | F2 | FR-001a |
| C2 | Explicit pair only | F2 | FR-001b |
| C3 | Single id rejected | F2, F5 | FR-001c |

### D. Customer identity

| ID | Edge case | Flow | FR |
|----|-----------|------|-----|
| D1 | Anonymous → vehicle owner | F2 | FR-006a (3) |
| D2 | JWT must match owner | F2, F4, F5 | FR-006a (1) |
| D3 | Optional `customerId` match | F2 | FR-006a (2) |
| D4 | Mismatch rejected | F2 | US1 #11–12 |

### E. Security

| ID | Edge case | HTTP | Flow |
|----|-----------|------|------|
| E1 | No Authorization | OK anonymous | F2 |
| E2 | Invalid JWT | **401** | F2 |
| E3 | Cross-owner read/cancel | **403** | F3, F4 |

### F. Concurrency & transactions

| ID | Edge case | Flow | SC |
|----|-----------|------|-----|
| FC-1 | Double book same slot | F2 | SC-002, SC-006 |
| FC-2 | Pessimistic lock order | F2, F5 | FR-009 |
| FC-3 | Overlap query inside TX | F2 | FR-009b |
| FC-4 | Cancel vs book race | F4 | T093 |
| FC-5 | Reschedule vs book race | F5 | SC-008, T092 |
| FC-6 | Lock timeout | F2 | T079 |

### G. Errors and observability

| ID | Edge case | Requirement | Test |
|----|-----------|-------------|------|
| G1 | RFC 7807 + stable `code` | SC-005 | T076 |
| G2 | `booking.conflicts` counter | plan P-1 | T040, T081 |
| G3 | Health/readiness public | US3 | T055 |

### H. Idempotency

| ID | Edge case | Flow | Test |
|----|-----------|------|------|
| H1 | Book replay | F2 | Scenario 7, T030–T031 |
| H2 | Cancel replay (header) | F4 | T094 |
| H3 | Purge expired keys | — | T080 |

### I. Lifecycle (P4)

| ID | Edge case | Flow | Policy |
|----|-----------|------|--------|
| I1 | Cancel releases overlap | F4 → F1/F2 | SC-007 |
| I2 | Second cancel idempotent | F4 | **200** |
| I3 | Reschedule cancelled row | F5 | **409** |
| I4 | Failed reschedule unchanged | F5 | FR-019a |

---

## Quickstart scenario map

| Scenario | Flows exercised | User stories |
|----------|-----------------|--------------|
| 1 — Anonymous book | F1 → F2-A | US1, US2 |
| 2 — Validation / conflict | F2-3, F2-12 | US1 |
| 3 — Stale check race | F1-10, F2-15 | US2, US1 |
| 4 — Concurrent | F2-16, F2-17 | US1, SC-006 |
| 5 — JWT optional | F2-10, F2-11, D2 | FR-011a |
| 6 — Range limit | F1-5 | US2 |
| 7 — Idempotency | H1 | US1 |
| 8 — Cancel | F2 → F4 → F1 | US6 |
| 9 — Reschedule | F2 → F5 | US7 |
| 10 — Discovery *(when documented)* | F0 | FR-021–022 |
| 11 — Shop hours & turnover | F1, F2 | FR-024–025 |

---

## Sequence diagrams

### Stale availability then book (US2 + US1)

```mermaid
sequenceDiagram
  participant Client
  participant API
  participant DB
  Client->>API: GET availability/check (bookable true)
  Note over Client,API: Another client books same slot
  Client->>API: POST /appointments
  API->>DB: TX lock tech+bay, overlap check
  DB-->>API: conflict
  API-->>Client: 409 BOOKING_CONFLICT
```

### Book with auto-assign

```mermaid
sequenceDiagram
  participant Client
  participant API
  participant Policy as SchedulingPolicy
  participant DB
  Client->>API: POST /appointments (no tech/bay)
  API->>Policy: eligible pairs for interval
  Policy-->>API: pick min techId, min bayId
  API->>DB: FOR UPDATE tech, bay; overlap; INSERT
  DB-->>API: commit
  API-->>Client: 201 + assigned ids
```

### Cancel releases slot

```mermaid
sequenceDiagram
  participant Client
  participant API
  participant DB
  Client->>API: POST .../cancel
  API->>DB: status CANCELLED
  Client->>API: GET availability/check (same start)
  API->>DB: overlap excludes CANCELLED
  API-->>Client: bookable true
```

---

## Out of scope (no baseline flow)

Waitlists, payments, DMS/parts, reminders, **admin UI**, **customer-facing UI**, statuses beyond **CONFIRMED** / **CANCELLED**, mandated microservices topology.

---

## Implementation vs test sessions (multi-agent)

**Runtime** = flows F0–F9. **Delivery** = [business-slices.md](./business-slices.md) (**Sxx** — one business outcome per agent).

| Flow | Example slices | TEST → IMPL (summary) |
|------|----------------|------------------------|
| F2 Book | S20–S27 | one slice ≈ one TEST + one IMPL cluster |
| F1 Availability | S30–S33 | S33 = stale check (T045 → T035) |
| F4 Cancel | S60–S62 | T062/T063 → T064–T066 |
| F5 Reschedule | S70–S71 | T069/T070 → T071–T072 |
| F0 Discovery | S50–S52 | T111/T088/T089 → T087/T106/T107 |
| Shop hours | S80–S83 | see slice table |

Full slice catalog + quickstart map: **business-slices.md**. Session rules: [implementation-sessions.md](./implementation-sessions.md).

---

## Maintenance

When **spec**, **openapi**, or **quickstart** change, update this file and [user-flows-and-task-traceability.md](./user-flows-and-task-traceability.md) traceability tables. New flows should get an **F*** id and a row in the cross-cutting index.