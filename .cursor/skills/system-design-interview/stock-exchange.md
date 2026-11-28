# Stock Exchange (Ch29)

## Problem & scope
- Hardest chapter: **microsecond latency**, absolute determinism, availability >= 99.99%. Counter-intuitive answer: put everything on one server, single thread, communicate via shared memory.
- Functional: stocks only; place and cancel limit orders (no amend); trading hours only; real-time fills and order book; risk checks (e.g. max 1M Apple shares/user/day); wallet (funds held for pending orders).
- Non-functional: 99.99%, fault tolerant, fast recovery; round trip ms-level with focus on **p99**; KYC, DDoS protection for public data pages. Scale: >=100 symbols, tens of thousands concurrent users, billions of orders/day.

## Back-of-envelope
- 1B orders/day over NYSE 9:30-16:00 (6.5 h): 1e9 / (6.5 x 3600) ≈ **43,000 QPS**; peak (open/close) ≈ 5x ≈ **215,000 QPS**.
- 99.99% = **8.64 s downtime/day**. Each network hop in a DC ≈ 500 µs; target is tens of µs.

## High-level design
Three flows with different latency needs; only trading flow is on the critical path.
```
Trading:  Client -> Broker -> Client gateway -> Order manager (+wallet, risk check)
          -> Sequencer -> Matching engine (+order book) -> Sequencer -> Order manager -> Gateway -> Client
Market data: Matching engine -> Market data publisher -> Data service -> Broker
Reporting:   Order manager -> Reporter -> DB (orders, executions)
```
| Component | Role |
|---|---|
| Client gateway | Auth, validate, rate limit, normalize, FIX; thin. Variants: web/app (HTTP), broker API (FIX), colo engine |
| Order manager | Risk + wallet checks, sends minimal fields to sequencer, tracks order state (tens of thousands of transitions -> fits event sourcing) |
| Sequencer | Assigns gapless sequence numbers to inbound orders and outbound results (two sequencers); fairness, replay recovery, exactly-once. Like two Kafka streams but Kafka too slow/unstable in latency |
| Matching engine | Order book per symbol; each match = 2 fills; deterministic: same input sequence -> same output (basis of HA) |
| Market data publisher | Rebuild order book/candles from fills |
| Reporter | Joins order + ack + fill into ExecutionReport for clearing, books, tax, compliance; accuracy over latency |
- API: `POST /v1/order {symbol, side, price, orderType:"limit", quantity}`; `GET /execution`; `GET /marketdata/orderBook/L2?symbol&depth`; `GET /marketdata/candles`.
- Data model: Product (static, cacheable: lotSize, tickSize...); Order (1) -> Execution (0..n). On critical path orders/executions are **in memory + sequencer event store**, not DB; Reporter writes DB.
- Market data: L1 best bid/ask + size; L2 price levels with total volume (depth); L3 per-order queue per level. Candlestick = open/close/high/low. FIX (1991) tag=value protocol.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Deployment | Microservices vs single server | Single server, comms via **mmap** (file in `/dev/shm`, <1 µs, no network/disk): multi-hop network (500 µs each) + disk (tens of ms) cannot reach tens of µs. Cost: needs replication (hot-warm, Raft) for HA |
| Threading | Multithreaded with locks vs single thread | Single-threaded app loop pinned to one CPU core: no context switch, no locks, predictable p99; cost: harder code, long task blocks loop |
| State storage | DB vs event sourcing | Event sourcing (immutable events, replay); order manager embedded as library in each component. Kafka simpler if ultra-low latency not needed |
| Event ordering | multiple writers vs one | Single **sequencer** as only writer to event store (no lock contention); needs standby sequencer |
| Matching engine HA | single vs hot-warm | **Hot-warm**: hot processes + publishes; warm processes same events silently, takes over instantly. Across machines/DCs replicate event store (reliable UDP, e.g. Aeron) |
| Leader election | manual vs Raft | Raft, 5 nodes quorum 3 (N/2+1); AppendEntries/heartbeat, RequestVote, split vote -> re-elect. RTO ~seconds, RPO ~0 |
| Failover trigger | auto vs manual | Start manual, automate once trusted; chaos engineering (false alarms cause needless failover; one bug can kill primary and backup) |
| Message encoding | text vs binary | SBE (Simple Binary Encoding) |
| Market data fan-out | TCP unicast vs multicast | Reliable UDP multicast (all receive simultaneously; needs retransmit) or shuffle subscriber order; fairness |
| Matching algorithm | FIFO vs variants | FIFO per price level; variant FIFO with LMM reserves share for Lead Market Maker |

## Deep dive
**Order book** (O(1) add/cancel/match, fast best bid/ask, iterate levels):
```
class PriceLevel { Price limitPrice; long totalVolume; DoublyLinkedList<Order> orders; }
class Book { Side side; Map<Price, PriceLevel> limitMap; }
class OrderBook { Book buyBook, sellBook; PriceLevel bestBid, bestOffer; Map<OrderID, Order> orderMap; }
```
| Op | How | Cost |
|---|---|---|
| Place | append to level's list | O(1) |
| Match | take head of list (FIFO) | O(1) |
| Cancel | `orderMap` lookup by id, unlink via prev/next | O(1); singly-linked list would be O(n) |
- Example: buy 2,700: sell level 100.10 holds 200+400+1,100+100=1,800 (consumed), remaining 900 matches first order 900 at 100.11; best ask becomes 100.11, spread widens.

**Matching `handleOrder`**: `if sequenceId != nextSequence -> OUT_OF_ORDER`; validate symbol/price/quantity -> INVALID_ORDER; NEW buy matches sellBook (and vice versa); CANCEL not in orderMap -> CANNOT_CANCEL_ALREADY_MATCHED, else remove + status CANCELED; match = min(remaining, counter order) until exhausted.

**Determinism**: functional (only event order matters, not clock; replay compresses gaps, replays very fast). Latency determinism: measure p99/p99.99 with **HdrHistogram**; investigate JVM safepoints and GC stop-the-world.

**Event sourcing flow**: FIX -> gateway (FIX->SBE) -> NewOrderEvent -> ring buffer -> sequencer (single writer) -> mmap event store -> matching engine -> OrderFilledEvent -> ring buffer -> sequencer; MDP and Reporter read the event store.

**Market data**: candlestick ring buffers preallocated, lock-free, cache-line padded (100 recent ticks for 1 min/1 h/1 day); candles in memory/column DB (KDB). L2/L3 sold in tiers (5 L2 levels free, 10 paid). Fairness: early data = seeing the future.
**Colocation**: broker servers in exchange DC, latency proportional to cable length; paid public service, so not unfair.
**DDoS**: separate public from internal services, cache rarely-changing data, fixed URLs (`/data/recent`, not `?from=&to=`) to defeat cache-busting, safelist/blocklist, rate limit.

## Pitfalls & bottlenecks
- DB or Kafka on critical path; multithreaded locking on one symbol; system time to decide match order; quoting only average latency.
- Eager auto-failover (false alarms); hot and warm crashing on the same poisonous event.
- Sequence gap -> engine refuses (OUT_OF_ORDER) and requests replay. Lost multicast packet -> NACK retransmit.
- Source extension: hot symbols (one thread/engine per symbol); at 10x split symbols into groups each with own sequencer/engine/event store (no global order across groups).

## Interview talking points
- Identify the critical path (gateway -> order manager -> sequencer -> matching engine) and push reporting/logging/market data off it.
- Order book = HashMap + doubly linked list for O(1).
- Sequencer + event sourcing + determinism enable recovery and HA (hot-warm, Raft).
- Why not microservices/Kafka here (hop ~500 µs, Kafka latency unpredictable) and when they are fine (reporting, crypto exchanges on cloud).
- Book's conclusion: an ideal exchange may be one giant server, even one process; DeFi uses AMM with no order book.
