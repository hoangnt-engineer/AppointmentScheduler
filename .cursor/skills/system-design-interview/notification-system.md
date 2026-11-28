# Notification System

**Problem & scope**: Send mobile push (iOS, Android), SMS and email via third parties. Triggered by internal services or scheduled jobs; contact info collected at app install/signup; users can opt out. 10M push + 1M SMS + 5M email per day.
Non-functional: soft real-time (slight delay under load OK), no lost notifications (late or out of order is OK), horizontal scale, one third-party outage must not affect other channels, only authenticated clients can send.

## Back-of-envelope
- 10 + 1 + 5 = 16M/day ~ 185/s average (self-computed; the book gives no QPS or storage estimate).
- Supplementary (assumptions): a marketing blast of 10M push in 10 min ~ 16,700/s, ~90x average -> design for peak; notification log ~1 KB/record = 16 GB/day, ~29 TB over 5 years (keep detailed logs ~90 days); SMS dominates cost (~$0.008/msg in US => ~$240K/month at 1M/day).

## High-level design
- Per-channel third-party path:

| Channel | Path | Notes |
|---|---|---|
| iOS push | Provider -> APNs -> iOS | Needs device token + JSON payload |
| Android push | Provider -> FCM -> Android | FCM unusable in China (use Jpush, PushY) |
| SMS | Provider -> Twilio/Nexmo -> phone | Commercial service |
| Email | Provider -> Sendgrid/Mailchimp -> inbox | Better delivery rate and analytics than own mail server |

- Version 1 (services -> one notification server -> third parties) problems: single point of failure; hard to scale DB/cache/processing independently; performance bottleneck (building content, waiting on third parties, peak overload).
- Improved design: move DB + cache out of notification servers; add servers with auto scale; add message queues to decouple.
- Flow: 1) service calls notification server API; 2) server fetches metadata (user info, device token, settings) from cache/DB; 3) pushes event to the right channel queue (iOS PN, Android PN, SMS, Email); 4) workers pull from queue; 5) workers call third party; 6) third party delivers to device.
- Notification servers: authenticated API, basic validation (email, phone), build content from cache/DB, enqueue. Third parties are pluggable.
- Data model: `user` (user_id, email, country_code, phone_number), `device` (id, device_token, user_id, last_logged_in_at; one user has many devices; push goes to all), `notification_setting` (user_id, channel, opt_in), notification log (for retry).
- Notification lifecycle for tracking: pending -> sent -> delivered -> click / unsubscribe; error from pending/sent.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Queue layout | One shared queue vs one per channel | One per channel: APNs outage doesn't block email; channels have different speed/quota. Cost: more queues and worker pools. |
| Delivery infra | Build own vs third party (APNs, FCM, Twilio, Sendgrid) | Third party: no sending infrastructure, good delivery rates; pluggable design to swap vendors (e.g. China). |
| Delivery guarantee | Exactly-once vs at-least-once + dedupe | At-least-once + dedupe by event ID (exactly-once impossible in distributed systems). |
| Reliability | Fire-and-forget vs notification log + retry | Worker writes log to DB, retries on failure; persistent failure alerts developers. |
| Timing | Strict real-time vs soft real-time | Soft: queue absorbs bursts, delay at high load. |
| Per-user volume | Unlimited vs rate limit | Rate limit per user (see `rate-limiter.md`); too many notifications make users disable them entirely. |
| Opt-out | Ignore vs check settings | Check `opt_in` per channel before sending (supplementary: add `category` so marketing off, security on). |

## Deep dive
- Dedupe: event arrives -> seen event ID? yes -> drop; no -> send. Redis: `SET dedup:{event_id} 1 NX EX 86400` (supplementary).
- Template: pre-built message with parameters, style, tracking links (consistent, fewer errors).
- Security: `appKey`/`appSecret` protect the push API; only authenticated clients may send.
- Queue monitoring: message count in queue is the main metric; steadily rising = add workers.
- Event tracking: open rate, click rate, engagement via analytics service (receives "pending" from server, "sent" from worker, "click" from device).
- iOS payload example: `{"aps":{"alert":{"title":"Game Request","body":"Bob wants to play chess","action-loc-key":"PLAY"},"badge":5}}`.
- Supplementary: three idempotency layers (API `Idempotency-Key`, `dedup:{event_id}` at intake, `notification_id + target` at worker); remaining gap: worker sends then dies before writing SENT (use `apns-collapse-id`); outbox pattern in calling service; separate transactional and marketing queues; SMS via second provider with circuit breaker; mark dead device tokens (`invalid_at`) when APNs reports unregistered.

## Pitfalls & bottlenecks
- Promising exactly-once; retries inevitably produce duplicates.
- Marketing blast floods the push queue and delays transactional messages -> separate queues/priorities; send marketing at fixed rate.
- Thundering herd on backend when millions open the app after a push: spread sends over 30-60 min with jitter.
- Retry storm hurting a weak provider: exponential backoff with jitter, retry cap, DLQ.
- Dead device tokens waste calls; template errors (missing parameter) hit millions -> validate on intake, canary templates.
- SMS pumping fraud and cost; spam from a buggy loop -> per user/service/template rate limits, kill switch.
- Calling APNs synchronously in the caller's request.

## Interview talking points
- Path through APNs, FCM, SMS service, email service; device token role.
- Name the 3 problems of version 1 (SPOF, hard to scale, bottleneck) and fix with per-channel queues + workers.
- State no exactly-once: notification log + retry + dedupe by event ID.
- Mention opt-in settings, rate limit, templates, appKey/appSecret, queue length as key metric.
- Follow-ups: OTP within 10 s (separate high-priority queue, two SMS providers, short TTL); sending at 9 AM local time (schedule per time zone batch, spread); read on one device, clear on others (collapse id, server-side inbox as source of truth); email open-rate reliability (clicks more trustworthy); cost levers (OTP via push/authenticator, SMS only if push fails, digests).
