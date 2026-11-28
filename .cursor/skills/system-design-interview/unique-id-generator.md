# Unique ID Generator (distributed)

**Problem & scope**: `auto_increment` only works on one DB. Need IDs that are unique, numeric only, fit in 64 bits, ordered by time (evening ID > morning ID of the same day, not necessarily +1), generated at > 10,000 IDs/s across many machines without coordination.
Snowflake is the answer; reused in chat and URL shortener chapters.

## Back-of-envelope
- Requirement: > 10,000 IDs/s. One machine: 12-bit sequence = 2^12 = 4,096 IDs/ms = ~4.1M IDs/s, so machine count is driven by availability, not load.
- 41-bit timestamp: 2^41 - 1 = 2,199,023,255,551 ms ~ 69 years from the epoch (use an epoch close to now to extend life).
- Addressable generators: 32 DC x 32 machines = 1,024 workers.
- Supplementary (assumptions): 10K/s avg -> ~315B IDs/year; 64-bit IDs = ~2.5 TB/year of ID column vs ~5 TB with 128-bit UUID (before indexes).

## High-level design
Four options compared, then Snowflake.

| Option | How | Pros | Cons |
|---|---|---|---|
| Multi-master | `auto_increment` step k (k = number of DBs): 1,3,5 / 2,4,6 | Simple | Hard across many DCs; IDs not time-ordered across servers; hard to add/remove servers |
| UUID | Each web server generates 128-bit ID | No coordination, scales with web servers; at 1B/s for 100 years ~50% chance of one collision | 128 bit not 64, not time-ordered, has letters |
| Ticket server (Flickr) | One central auto_increment DB | Numeric, easy, fine for small/medium | Single point of failure; multiple ticket servers hard to sync |
| Snowflake (Twitter) | Split 64 bits into sections | Meets all requirements | Needs clock synchronization |

Snowflake layout:

| Part | Bits | Meaning |
|---|---|---|
| Sign | 1 | Always 0, reserved |
| Timestamp | 41 | ms since epoch; Twitter default epoch 1288834974657 (2010-11-04 01:42:54 UTC) |
| Datacenter ID | 5 | 2^5 = 32 DCs |
| Machine ID | 5 | 32 machines per DC |
| Sequence | 12 | Incremented per ID in the same ms on the same machine; reset to 0 each ms |

`ID = (timestamp - epoch) << 22 | datacenter << 17 | machine << 12 | sequence`

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| ID scheme | Multi-master, UUID, ticket server, Snowflake | Snowflake: only one satisfying 64-bit + time-sortable + no central point. |
| Bit allocation | Timestamp vs sequence vs worker | Low concurrency, long-lived app: fewer sequence bits, more timestamp bits. |
| Worker ID assignment | Static config vs lease (etcd/ZooKeeper/SQL table with lease) | Lease with TTL: static config risks duplicate IDs (book: wrong DC/machine ID can cause collisions); dead pods' IDs reclaimed automatically. |
| Clock sync | NTP step vs slew | NTP; a backward-running clock can create duplicates. Prefer slew over step (supplementary). |
| Format for new systems (supplementary) | UUID v7 (128-bit, time-ordered, no worker IDs), ULID, Sonyflake | Snowflake if exactly 64 bit required or table is huge; UUID v7 otherwise. |
| Dense short IDs (supplementary) | Segment allocation | `UPDATE id_segment SET max_id = max_id + step`; service holds range in RAM (useful for URL shortener codes). |

## Deep dive
- DC ID and machine ID are fixed at startup.
- Timestamp in the high bits makes IDs sortable by time.
- Decode example: 41-bit timestamp 297616116568 + epoch 1288834974657 = 1586451091225 ms = 2020-04-09 16:51:31 UTC.
- Wrap-up points: assumes all servers share a clock (NTP); tune section lengths; the generator is a critical high-availability component.
- Worker lease (supplementary): hold lease (TTL 10 s, renew every 3 s) on `/idgen/dc/<dc>/workers/<id>`; persist `last_ts`; on startup wait until clock > `last_ts`. Stop generating if lease is uncertain.
- Generate logic (supplementary): `now > last_ts` -> sequence = 0; `now == last_ts` -> sequence++, wait next ms on overflow; `now < last_ts` -> wait if small drift, else reject.
- Return 64-bit IDs as strings in JSON (JavaScript is exact only to 2^53 - 1).

## Pitfalls & bottlenecks
- Clock moving backwards: small drift (< ~5 ms) wait; large drift reject and remove node from LB.
- Two processes with the same worker ID -> duplicates.
- Lease expiring while process still runs (GC pause, flaky network) -> two holders; stop on doubt.
- More than 4,096 IDs in one ms -> wait for next ms.
- Only 32 IDs per DC may be too few for many embedded-library processes: merge DC+machine into a 10-bit worker ID leased dynamically.
- Ordering is approximate across machines (clock skew of a few ms); strict only within a machine. Don't use IDs for causal order.
- IDs leak creation time/DC/machine and growth rate; predictable IDs are not secrets (IDOR); expose a separate public ID.
- Timestamp overflow after ~69 years; leap seconds (use leap smear time source).

## Interview talking points
- Compare the 4 options against the requirements (64 bit, time-sorted); pick Snowflake.
- Draw 1 + 41 + 5 + 5 + 12 bits; compute ~69 years and 4,096 IDs/ms/machine.
- Clock-backwards risk and NTP; how worker IDs are assigned safely.
- Follow-ups: clock goes back 100 ms? (reject, alert); UUID v7 vs Snowflake; why not microsecond timestamps; how to prove no duplicates (worker uniqueness + monotonic time + no sequence overflow, plus tests and sampling job).
- Generate the ID once at the client/first step and reuse it as idempotency key across retries.
