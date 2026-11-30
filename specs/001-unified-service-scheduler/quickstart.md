# Quickstart: Validation Scenarios (001)

Prerequisites: Docker, JDK 21, implementation present (after tasks.md). Until then, use this as the acceptance checklist.

Seed minimum: at least **2 technicians**, **2 service bays**, and **2 service types**, with fixed demo UUIDs shared by README and tests ([spec.md](./spec.md) Dependencies; [data-model.md](./data-model.md) demo section).

Implementation defaults (milestones, grid, seed IDs, CI vs Compose): [plan.md](./plan.md) § **Implementation defaults (grill 2026-11-29)**.

Use **short availability ranges** (e.g. ≤7 days) in manual checks; all times **UTC** ISO-8601.

**Manual gate (**`T060`**):** scenarios **1–7** only. Scenarios **8–10** are optional P4/P3 product checks; **Scenario 11** (shop hours/turnover) runs after Phase 13 — see below.

## Setup (target)

```bash
docker compose up -d
./gradlew bootRun
# or: ./gradlew test
```

## Scenario 1 — Anonymous book (US1)

1. `GET /api/v1/dealerships/{id}/availability?serviceTypeId=&from=&to=` — expect `slots[]` with pair ids.
2. `POST /api/v1/appointments` with `vehicleId`, `serviceTypeId`, `dealershipId`, `startTime` (no tech/bay).
3. Expect **201** and response with customer, vehicle, technician, serviceBay.

## Scenario 2 — Unavailable / validation (US1)

1. Book overlapping slot on same technician — expect **409** `BOOKING_CONFLICT`.
2. Send only `technicianId` without `serviceBayId` — expect **400** validation.

## Scenario 3 — Availability vs book race (US2)

1. `GET .../availability/check?startTime=` → `bookable: true`.
2. Complete a booking for that slot from another client.
3. Second `POST` same start — expect **409**; no double row.

## Scenario 4 — Concurrent (SC-006)

`ConcurrentBookingIT` (two cases):

1. Two parallel `POST`s for the **same** `startTime` (auto-assign) — one **201**, one **409**.
2. Two parallel `POST`s with **different** explicit pairs sharing one **technician** — one **201**, one **409**.

## Scenario 5 — JWT optional (FR-011a)

1. `POST` without `Authorization` — succeeds (anonymous).
2. `POST` with invalid Bearer — **401**.
3. Valid token with `customer_id` matching vehicle owner — **201**; mismatch — **400/403**.

## Scenario 6 — Range limit (P-3)

`from`/`to` span > 31 days — **400** `RANGE_TOO_WIDE`.

## Scenario 7 — Idempotency (grill Q7)

1. `POST /appointments` with header `Idempotency-Key: demo-book-1` — **201**.
2. Retry same body and key — **201** with same `id` (no second appointment row).
3. Same key, different `startTime` — **400** `IDEMPOTENCY_KEY_REUSED`.

## Scenario 8 — Cancel (US6, P4)

1. `POST /appointments` → note `id`.
2. `POST /appointments/{id}/cancel` → **200**, `status: CANCELLED`.
3. `GET .../availability/check` at former `startTime` → `bookable: true` (or new book succeeds).

## Scenario 9 — Reschedule (US7, P4)

1. Book appointment at T1.
2. `POST /appointments/{id}/reschedule` with new `startTime` T2 (eligible free slot) → **200**, updated interval.
3. Attempt reschedule to T1 while another booking holds T1 → **409**, appointment still at T2.

## Scenario 11 — Shop hours & turnover (P2, senior slice)

**After Keyloop gate (`T056`).** Not part of manual **T060** (scenarios 1–7). Run after Phase 13 (**T099–T103**) or via **`OpeningHoursIT` / `TurnoverBufferIT`** on **T103**.

Prereq: `scheduling.turnover-minutes=15`, demo dealership `Europe/London` hours Mon–Fri 08:00–17:00.

1. `POST` book at **07:30 UTC** on a Monday slot that is **07:30 local** (winter) — expect **400** outside hours (or pick explicit out-of-hours instant from README).
2. Book **08:00–08:30** oil change; book second job **08:30** same tech — expect **409** (turnover blocks; need start ≥ first `end + 15m`).
3. Set `scheduling.turnover-minutes=0` in `application-test.yml`; repeat adjacent book — expect **201** (Keyloop adjacent mode).

## Scenario 10 — Discover dealership & catalog (P3, optional)

1. `GET /api/v1/dealerships/{id}` — **200** with `name`, `timeZone`.
2. `GET /api/v1/dealerships/{id}/service-types` — **200** with `durationMinutes` for booking/availability.
3. Use returned `serviceTypeId` in Scenario 1 step 1.

## References

- All flows & edge cases: [user-flows-and-edge-cases.md](./user-flows-and-edge-cases.md)
- API contract: [contracts/openapi.yaml](./contracts/openapi.yaml)
- Data model: [data-model.md](./data-model.md)
- Spec: [spec.md](./spec.md)