# Live Chat, Chatbot and Human Support Agents

Backend for in-app support on the **web app, Android app and iOS app**. The same REST + STOMP/WebSocket API
serves all three clients.

```
User (web / Android / iOS)                         Support agent (web console / app)
  |  POST /v1/support/conversations                  |  PUT /v1/support/agent/me/status {ONLINE}
  v                                                  v
 BOT ── "Talk to an agent" / item issue / ──> WAITING_FOR_AGENT ──auto-assign / claim──> ASSIGNED
  |      bot did not understand (N times)                                                  |
  └──"That's all, thanks"──> RESOLVED <──────────────── agent resolves ───────────────────┘
                              | user writes again -> reopens (same agent, else bot)
  any open status ──user / agent closes, or idle (24h) ──> CLOSED (final)
```

* **Chatbot** (`RuleBasedChatbot`): greets, answers order status / cancellation / refund / delay / account questions
  from live order data, offers quick-reply buttons, and hands over to a human when asked, for missing / damaged items,
  or after `app.support.max-bot-fallbacks` misunderstood messages. Replace it with an LLM engine by providing a
  `@Primary ChatbotEngine` bean.
* **Human agents**: users with role `SUPPORT_AGENT` (grant with `PATCH /v1/admin/users/{userId}/role
  {"role":"SUPPORT_AGENT"}`) or `ADMIN`. ONLINE agents get chats assigned automatically (least loaded first, up to
  `maxConcurrentChats`); waiting chats are re-distributed when an agent goes online or frees a slot.
* **Real time**: STOMP over WebSocket; **offline users** (app in background / closed) get **FCM pushes**
  (`data.type = SUPPORT_CHAT`, `data.conversationId`) through the device tokens already registered at
  `POST /v1/notifications/device-tokens`.
* **Attachments**: upload with `POST /v1/uploads?purpose=CHAT_ATTACHMENT` (JPEG/PNG/WEBP/PDF, 10 MB, private,
  signed URLs), then send the `fileId` as `attachmentFileId`.
* **Reliability on mobile networks**: `clientMessageId` makes sends idempotent; after a reconnect fetch
  `GET .../messages?afterId=<last id>`; REST-only clients can poll the same endpoint.

## REST - user side (any signed-in role) `/api/v1/support`

| Method | Path | Purpose |
|---|---|---|
| GET | `/config` | WebSocket paths, STOMP destinations, bot name, categories |
| POST | `/conversations` | Start chat `{channel, category, subject, orderType, orderId, message, clientMessageId, requestAgent}` |
| GET | `/conversations?activeOnly=` | My chats (paged, newest activity first) |
| GET | `/conversations/{id}?limit=` | Chat + newest messages |
| GET | `/conversations/{id}/messages?afterId=&beforeId=&limit=` | History / catch-up |
| POST | `/conversations/{id}/messages` | Send `{body, attachmentFileId, quickReplyPayload, clientMessageId}`; returns own message + bot reply |
| POST | `/conversations/{id}/escalate` | Talk to a human |
| POST | `/conversations/{id}/read` | Read receipt `{lastReadMessageId?}` |
| POST | `/conversations/{id}/close` | Close |
| POST | `/conversations/{id}/rating` | `{rating 1-5, comment}` once RESOLVED / CLOSED |

Quick-reply payloads: `ORDER_STATUS, CANCEL_ORDER, PAYMENT_REFUND, DELIVERY_DELAY, ITEM_ISSUE, ACCOUNT_HELP,
TALK_TO_AGENT, RESOLVED, MAIN_MENU`.

## REST - agent desk (`SUPPORT_AGENT` / `ADMIN`) `/api/v1/support/agent`

| Method | Path | Purpose |
|---|---|---|
| GET | `/me` | Agent profile (created on first use, OFFLINE) |
| PUT | `/me/status` | `{availability: ONLINE/AWAY/OFFLINE, maxConcurrentChats}` |
| GET | `/agents` | All agents with load (transfer targets) |
| GET | `/conversations?scope=MINE/QUEUE/ALL&status=&category=&requesterId=` | Lists |
| GET | `/conversations/{id}`, `/conversations/{id}/messages` | Details / history |
| POST | `/conversations/{id}/claim` | Take a waiting / bot chat |
| POST | `/conversations/{id}/messages` | Reply (auto-claims unassigned chats) |
| POST | `/conversations/{id}/read` | Read receipt |
| POST | `/conversations/{id}/transfer` | `{agentUserId, note}` |
| POST | `/conversations/{id}/release` | Back to queue (another agent gets it) |
| POST | `/conversations/{id}/resolve` | Resolve (user may reopen / rate) |
| POST | `/conversations/{id}/close` | Close for good |

Admin: `GET /api/v1/admin/support/stats` - counts by status, queue length, online/away agents, average rating.

## WebSocket / STOMP

* Endpoint: `wss://<host>/api/ws` (native WebSocket - Android: e.g. *StompProtocolAndroid* / Krossbow;
  iOS: *SwiftStomp* / StompClientLib; web: `@stomp/stompjs`) or `https://<host>/api/ws-sockjs` (SockJS fallback).
* CONNECT header: `Authorization: Bearer <accessToken>` (same JWT as REST). Reconnect with a fresh token after refresh.
* Heart-beats: 10 s / 10 s.

| Direction | Destination | Payload |
|---|---|---|
| subscribe | `/user/queue/support` | `SupportRealtimeEvent {type, conversationId, at, data}` |
| subscribe | `/user/queue/errors` | `{code, message, receiptId}` |
| subscribe (agents) | `/topic/support.desk` | `CONVERSATION_UPDATED` for every chat (queue / dashboards) |
| send | `/app/support.conversations.{id}.send` | `SendMessageRequest` |
| send | `/app/support.conversations.{id}.typing` | `{typing: true/false}` (user or assigned agent) |
| send | `/app/support.conversations.{id}.read` | `{lastReadMessageId}` |
| send (agents) | `/app/support.agent.conversations.{id}.send` / `.read` | as above |

Event types: `MESSAGE_CREATED` (data = message), `CONVERSATION_UPDATED` (data = conversation: status, agent,
unread count, `otherSideLastReadMessageId` for "seen" ticks), `TYPING`, `READ`.

## Deployment notes

* Reverse proxy must forward WebSocket upgrades for `/api/ws` and `/api/ws-sockjs`, e.g. nginx:
  `proxy_http_version 1.1; proxy_set_header Upgrade $http_upgrade; proxy_set_header Connection "upgrade";
  proxy_read_timeout 3600s;`
* The in-memory STOMP broker serves one API instance. For several instances use `enableStompBrokerRelay`
  (RabbitMQ / ActiveMQ STOMP plugin) in `WebSocketConfig`.
* Settings: `app.support.*` in `application.properties` (`SUPPORT_BOT_ENABLED`, `SUPPORT_BOT_NAME`,
  `SUPPORT_AUTO_HANDOFF`, `SUPPORT_MAX_CONCURRENT_CHATS`, `SUPPORT_INACTIVITY_AUTO_CLOSE`, `SUPPORT_PHONE`).
* Database: Flyway migration `V16__create_support_chat.sql`.

