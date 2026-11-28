# Chat System (WhatsApp/Messenger/Slack/Discord)

## Problem & scope
- Functional: 1:1 chat, small group chat (max 100), online presence, multi-device login, push notification for offline recipients. Text only, messages < 100,000 chars, history kept forever, no E2E encryption initially.
- Non-functional: low latency, 50M DAU, survive chat server failure, no SPOF.
- Core questions: protocol so the server can push, stateful vs stateless split, message ID generation, multi-device sync, presence.

## Back-of-envelope
- 1M concurrent users x ~10 KB per connection = ~10 GB; one server could hold it in theory, but that is a SPOF (say so explicitly).
- Messenger/WhatsApp handle ~60B messages/day, so history is huge. Read:write for 1:1 ~1:1.
- Heartbeat every 5 s; offline after 30 s without one (illustrative).
- Extension (assumptions): 40 msgs/user/day -> 2B msgs/day ~23,000/s (peak ~46,000/s). ~200 B/msg -> ~400 GB/day, ~146 TB/yr, ~730 TB in 5 yrs (x3 replication ~2.2 PB). Storage, not QPS, decides the KV node count. Heartbeats: 10M online / 5 s = 2M/s, handle in RAM and write KV only on state change.

## High-level design
- Clients never talk directly; each connects to the chat service.
- Components:

| Component | Type | Role |
|---|---|---|
| API servers | stateless | login, signup, profile, groups, auth (HTTP) |
| Service discovery (Zookeeper) | stateless | picks best chat server (location, capacity) |
| Chat servers | stateful | send/receive over WebSocket; client stays on one server while alive |
| Presence servers | stateful | online/offline status |
| Notification servers | - | push via third party when recipient offline |
| KV store | storage | chat history, presence |

- 1:1 flow: A sends -> chat server 1 -> get message ID from ID generator -> message sync queue -> store in KV. If B online: forward to B's chat server -> WebSocket. If offline: push notification server.
- Login flow: LB -> API (auth) -> service discovery returns chat server -> client opens WebSocket.
- Other data (profile, settings, friends) in replicated/sharded relational DB.

## Key decisions & trade-offs
| Decision | Options | Choice & why |
|---|---|---|
| Receive protocol | Polling, long polling, WebSocket | WebSocket for both send and receive: server can push, port 80/443 passes firewalls. Long polling fails: sender/receiver may hit different servers, server cannot detect client disconnect, wasteful for quiet users. Cost: stateful servers |
| Sending | HTTP keep-alive vs WebSocket | Single WebSocket for both keeps design simple (keep-alive is enough alone) |
| History store | Relational vs KV | KV (HBase at Messenger, Cassandra at Discord): horizontal scale, low latency, handles long tail; big indexes hurt relational. Cost: no auto_increment |
| Message ID | Global 64-bit (Snowflake) vs local sequence | Local sequence per channel/1:1 pair: unique within a conversation is enough for ordering, easier. Cost: not globally unique |
| Ordering | `created_at` vs `message_id` | `message_id`: two messages can share a timestamp |
| Group delivery | Copy to each member's inbox vs fan-out on read | Copy into each member's sync queue: simple sync, fine for small groups (WeChat: 500 cap). Cost: copies scale with group size, unusable for huge groups |
| Presence | React to disconnect vs heartbeat | Heartbeat (5 s, 30 s threshold): avoids flicker on tunnels/flaky nets. Cost: offline detected up to 30 s late |
| Presence fan-out | Pub/sub per friend pair | Channel per pair (A-B, A-C...), fine for small groups; for 100,000-member groups fetch status only on join/refresh |

## Deep dive
- Data model:
```
message(message_id PK, message_from, message_to, content, created_at)
group_message(channel_id, message_id, user_id, content, created_at)  -- PK (channel_id, message_id), partition key channel_id
presence(user -> status, last_active_at)
```
- Multi-device sync: each device keeps `cur_max_message_id`; new messages = recipient is current user AND `message_id > cur_max_message_id`. E.g. phone 653, laptop 842: each pulls its own delta.
- Presence: login writes `{online, last_active_at}`; logout writes offline; heartbeat refreshes. No heartbeat for 30 s -> offline.
- Failure: a chat server holds hundreds of thousands of connections; on death Zookeeper assigns a new server and the client reconnects.
- Extension (not in book): ack only after durable quorum write; delivery at-least-once + client dedupe by `message_id`; `client_msg_id` dedupe on retry returns old ID; one-time WebSocket ticket (60 s) instead of token in URL; Redis `route:{user_id}` maps device to chat server; Cassandra partition `(conv_id, bucket)` with `message_id` DESC; `device_cursor` and `user_conv(last_message_id, last_read_id)` tables; per-group read state via `last_read_id` instead of per-message.
- Extension (multi-region): each conversation has a home region owning its sequence; cross-region sends are forwarded to the home region.

## Pitfalls & bottlenecks
- "One server is enough": SPOF.
- Marking offline on instant disconnect: status flicker.
- Ordering by `created_at`.
- Reconnect storm when a server dies or on deploy: client backoff with jitter; drain connections gradually, no mass restart.
- Seq generator loss after failover: reuse of IDs; jump sequence ahead after failover.
- Backpressure from slow clients: cap per-connection send buffer, then close and let client re-sync.
- Large-group pub/sub presence and inbox copy do not scale.
- E2E encryption breaks server-side search and complicates multi-device (per-device keys, sender keys for groups); metadata still leaks.

## Interview talking points
- Compare polling vs long polling vs WebSocket and why long polling fails.
- Split stateless (API) from stateful (chat/presence); service discovery picks the chat server.
- KV store for history with a reason (long tail, scale); sort by `message_id`, local sequence IDs.
- Multi-device sync via `cur_max_message_id`; offline users get push, then sync on reconnect.
- Heartbeat presence, and knowing pub/sub does not scale to huge groups.
- Follow-ups: media (compress, object storage, thumbnails, signed upload URLs), E2E encryption, client-side cache, edge cache (Slack Flannel), message retry via queue, how to show group read receipts cheaply.
