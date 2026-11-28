# Payment System (Ch27)

## Problem & scope
- E-commerce payment backend (Amazon-like): **pay-in** (collect from buyers) and **pay-out** (pay sellers monthly). Cards via a third-party **PSP** (Stripe, Braintree, Square); we never store card data (security/PCI). One currency assumed.
- Non-functional: reliability and fault tolerance. Money must never be lost or charged twice; async **reconciliation** between internal services (payment, accounting) and external ones (PSP).
- Load is small, so the design is about correctness, not throughput.

## Back-of-envelope
- 1,000,000 transactions/day / 10^5 s = **10 TPS** -> trivial for one DB; focus on correctness.
- (Source's own assumptions, not book numbers: peak ~100 TPS design, ~7 DB writes per txn, ~7.4 KB/txn ≈ 2.7 TB/year, idempotency keys 24h ≈ 200 MB.)

## High-level design
```
User -> Payment service -> Payment DB
          |-> Payment executor -> Executor DB -> PSP -> Card schemes (Visa/MC)
          |-> Wallet (merchant balance) -> Wallet DB
          |-> Ledger (append-only double-entry) -> Ledger DB
```
- API: `POST /v1/payments` (checkout_id, buyer_info, credit_card_info/token, payment_orders[]), `GET /v1/payments/{:id}`. `payment_order`: seller_account, **amount (string)**, currency (ISO 4217), payment_order_id (globally unique, sent to PSP as idempotency key/nonce).
- Payment service: orchestrates, runs risk check first (AML/CFT, usually third-party). Executor: runs one payment order via PSP (one event has many orders).
- Pay-in flow: event saved -> per order executor -> PSP -> on success update wallet -> call ledger (append).
- Pay-out: same components, PSP replaced by a payable provider (e.g. Tipalti); lots of bookkeeping/regulation.
- Order status: `NOT_STARTED -> EXECUTING -> SUCCESS | FAILED`; flags `wallet_updated`, `ledger_updated`; `is_payment_done` on event when all orders succeed. A periodic job alerts on orders stuck too long.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Datastore | Relational ACID vs NoSQL/NewSQL | Relational with ACID: proven (5+ yrs at big finance cos), good tooling, easy to hire DBAs; speed irrelevant at 10 TPS |
| Card handling | API integration vs hosted payment page | Hosted page (iframe/widget/SDK page): card data never touches our servers, avoids PCI DSS burden; cost: depend on PSP UI/flow |
| Amount type | double vs string | String: no rounding errors across protocols/hardware, handles huge (5x10^14 yen) and tiny (10^-8 satoshi) values; parse only when computing |
| Service comms | Sync HTTP vs async (queue/Kafka) | Async for large systems: loose coupling, fault isolation, scales; lose simplicity/instant consistency. One receiver -> queue; many receivers -> Kafka (messages not deleted) |
| Duplicate charge | none vs retry + idempotency | Exactly-once = at-least-once (retry) + at-most-once (idempotency key); store key as PK |
| Retry strategy | immediate, fixed, incremental, exponential backoff, cancel | Exponential backoff (1s,2s,4s...) for lasting network faults; cancel if permanent; return error + `Retry-After` header |
| Failed payments | drop vs retry queue + DLQ | Retryable -> retry queue; non-retryable -> store error in DB; over retry limit -> dead letter queue (debug, isolate poison messages) |
| Replication lag | primary-only reads vs consensus | Primary-only: simple, no scaling (replicas wasted). Consensus (Paxos/Raft, YugabyteDB, CockroachDB): consistent + uses replicas, more complex |
| External systems | trust vs verify | Never trust; idempotency + nightly reconciliation even if PSP API is idempotent |

## Deep dive
**Double-entry ledger**: each txn writes two entries, same amount; debit buyer $1, credit seller $1; all entries sum to 0 (lose a cent = someone gained one). End-to-end traceability and consistency. Reference: Square "Books" (immutable double-entry service).

**Hosted payment page flow** (9 steps):
1. Browser checkout -> payment service. 2. Service registers with PSP: amount, currency, expiry, redirect URL, **nonce** (UUID, usually payment_order_id => register exactly once). 3. PSP returns **token** (PSP-side UUID for that registration). 4. Service **stores token before showing page**. 5. Browser shows PSP page with token. 6. User enters card, PSP processes. 7. PSP returns result. 8. Browser redirects to redirect URL with status (`?tokenID=..&payResult=..`). 9. PSP calls **webhook** (server-to-server, async) -> update `payment_order_status`.
- Redirect URL (browser returns) != webhook URL (PSP calls server). Any of the 9 steps can fail on an unreliable network -> reconciliation.

**Idempotency via unique constraint**: client generates UUID (e-commerce: often cart ID) sent as header `idempotency-key: <value>` (Stripe, PayPal); keys expire. Insert key as PK: success = new request, process; duplicate-key error = seen, return last result without reprocessing; concurrent same key: one processed, other gets **429**.
- Double click: 2nd request returns latest status. Lost PSP response: nonce -> token -> unique order; token is the PSP-side idempotency key, so PSP dedupes and returns previous status.

**Reconciliation**: nightly PSP/bank settlement file (balances + all txns) parsed and compared to ledger; also ledger vs wallet. Mismatches go to finance team in 3 classes: (1) classifiable & automatable -> engineers auto-fix; (2) classifiable but automation not worth it -> manual fix queue; (3) unclassifiable -> special investigation queue.

**Delayed payments** (seconds to days): PSP risk review or 3D Secure -> PSP returns *pending*, client shows status page; PSP notifies by webhook (some PSPs require polling).

**Consistency**: internal services -> exactly-once; PSP -> idempotency + reconciliation.

**Security**: HTTPS (eavesdropping), encrypt + integrity monitoring (tampering), SSL + certificate pinning (MITM), multi-region DB replication + snapshots (data loss), rate limit + firewall (DDoS), tokenization (card theft), PCI DSS, address verification/CVV/user behavior analysis (fraud).

## Pitfalls & bottlenecks
- Treating a PSP timeout as FAILED -> double charge on retry; keep order `EXECUTING`, re-query PSP with same nonce/token.
- Using `double` for money; storing card numbers; publishing events without atomicity with the DB write (source's extension suggests outbox).
- Retry storms overload services; add backoff.
- Reconciliation detects late and needs humans for classes 2 and 3.

## Interview talking points
- Recognize 10 TPS is tiny: the problem is correctness, not scale.
- Draw the 9-step pay-in flow and roles: payment service, executor, PSP, ledger, wallet.
- Double-entry ledger sums to zero; amount is a string.
- Hosted page with nonce/token/redirect URL/webhook; webhook is the source of truth, not the browser redirect.
- Exactly-once = retry + idempotency key via unique constraint; retry queue + DLQ.
- Reconciliation is the last line of defense; never trust external systems.
