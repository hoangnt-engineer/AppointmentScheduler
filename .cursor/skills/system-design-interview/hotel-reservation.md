# Hotel Reservation System

Same solution applies to Airbnb, flight and movie ticket booking.

## Problem & scope
- Chain of 5,000 hotels / 1M rooms; view hotel and room pages, book, cancel, admin CRUD; pay in full at booking; website/app only; **overbooking 10%**; dynamic pricing. Search is out of scope.
- Non-functional: high concurrency on hot rooms (peak season, big events); moderate latency (a few seconds per booking is OK). Correctness under contention matters, not throughput.

## Back-of-envelope
- Reservations/day = 1M rooms x 70% occupancy / 3 nights avg stay = ~240,000/day -> ~3 TPS (low).
- Funnel (10% continue, 90% drop, no prefetch): hotel/room detail 300 QPS, booking confirmation page 30 QPS, reservation 3 QPS.
- `room_type_inventory`: 5,000 hotels x 20 room types x 2 years x 365 = 73M rows (fits one DB, but replicate across regions/AZ since a single server is a SPOF).

## High-level design
- Client -> CDN (static) + public API gateway (rate limit, auth, routing). Internal API (behind VPN) for admin via Hotel Management Service.
- Services (gRPC between them): Hotel (static info, cached), Rate (price per day by expected occupancy), Reservation (bookings + inventory), Payment (pending -> paid / rejected), Guest, Hotel Management.
- Reservation Service calls Rate Service for total price.
- API: `GET /v1/hotels/ID`, `.../rooms/ID`, `POST /v1/reservations`, `DELETE /v1/reservations/ID`, `GET /v1/reservations`. POST body uses `roomTypeID`, `roomCount`, `reservationID` (idempotency key).
- Tables: `hotel`, `room`, `room_type_rate(hotel_id, date, rate)`, `room_type_inventory(hotel_id, room_type_id, date, total_inventory, total_reserved)`, `reservation(reservation_id PK, hotel_id, room_type_id, start_date, end_date, status, guest_id)`, `guest`.
- Status: pending -> canceled | paid | rejected; paid -> refunded.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Database | Relational vs NoSQL | Relational: read-heavy, ACID prevents negative balance/double charge/double booking, clear entities. Must shard when large. |
| Booking granularity | `room_id` vs `room_type_id` | Room type: guests book a type; specific room assigned at check-in (room_id fits Airbnb listings, not hotels). One inventory row per day makes date-range queries easy; job adds rows daily (2 years pre-created). |
| Double-click | Disable button client-side vs idempotent API | Idempotent API: `reservation_id` as idempotency key guarded by PK unique constraint; client-side hiding is untrustworthy. |
| Race on last room | Pessimistic lock / optimistic lock / DB constraint | Optimistic or constraint (low contention, ~3 QPS). Pessimistic not recommended: deadlocks, doesn't scale. |
| Scale | Shard by `hotel_id` | `hash(hotel_id) % N`; queries always pick hotel first. 30,000 QPS / 16 shards = 1,875 QPS/shard. |
| Reads | Redis inventory cache + CDC | Cache may lag; DB is source of truth at booking time. |
| Cross-service consistency | 2PC vs Saga vs same DB | Keep reservation + inventory in one relational DB (ACID); avoid 2PC (blocking) and Saga (compensations for every step). Less pure microservice. |

## Deep dive
- **Availability check** (overbooking: `total_reserved + n <= 110% x total_inventory`):
```sql
SELECT date, total_inventory, total_reserved FROM room_type_inventory
WHERE room_type_id = ? AND hotel_id = ? AND date BETWEEN ? AND ?
-- each row: if total_reserved + n > 110% * total_inventory then ROLLBACK
UPDATE room_type_inventory SET total_reserved = total_reserved + n
WHERE room_type_id = ? AND date BETWEEN ? AND ?
```
- **Race (non-serializable)**: T1 and T2 both read 99, both check `99+1 <= 100`, both write 100, both commit -> two guests, one room.
- **Pessimistic**: `SELECT ... FOR UPDATE`; T2 waits, then sees 100 and rolls back. Good for high contention; risk of deadlock, long locks.
- **Optimistic**: add `version` column; `UPDATE ... SET total_reserved = total_reserved + n, version = version + 1 WHERE ... AND version = :read_version`; 0 rows updated = conflict, retry. Use version numbers, not timestamps (clock skew). Under high contention only 1 of N wins per round.
- **DB constraint**: `CONSTRAINT check_room_count CHECK (total_inventory - total_reserved >= 0)` (with 110% factor for overbooking). Drawbacks: many failures under contention, hard to version-control, not all DBs support it (migration pain).
- **Idempotent booking flow**: user picks room type/dates -> service generates unique `reservation_id` (global ID generator) and returns confirmation page -> first submit inserts -> second submit hits unique violation and is rejected.
- **Inventory cache**: Redis key `hotelID_roomTypeID_{date}` -> rooms available; TTL + LRU (only current/future matters). Write path: DB first, then cache async via app code or CDC (Debezium source connector + Redis sink).
- **Data growth**: keep current/future reservations hot, archive history to cold storage; shard by `hotel_id`.
- Supplementary (not core book): reserve first, pay second; sweeper cancels expired `pending` holds and returns inventory; outbox for events; reconcile with payment provider.

## Pitfalls & bottlenecks
- Schema keyed by `room_id` is wrong for hotels.
- Optimistic lock/constraint produce retry storms or "sold out" surprises under high contention.
- Cache stale vs DB: user sees available, booking fails; refresh fixes it (acceptable).
- Pessimistic locks on long transactions or many entities block others and can deadlock.
- 2PC blocks if a node fails; Saga needs compensation code.
- Inventory DB is the scale bottleneck for Booking.com-scale (~1,000x, 30,000 QPS); stateless services scale by adding servers.

## Interview talking points
- Estimation yields only ~3 TPS (funnel 300/30/3): the concern is contention, not volume. Say sharding is not needed at 3 TPS.
- Spot the `room_id` schema mistake; move to `room_type_inventory`.
- Idempotency via unique constraint, not client behavior.
- Draw the T1/T2 timeline; compare the three fixes and justify the pick.
- Shard by `hotel_id`; cache can lag, DB decides; know 2PC vs Saga and when to avoid them.
- Expect: "overbooking?" (change the condition to 110%), "price changed between view and book?", "how to prove no double booking?"
