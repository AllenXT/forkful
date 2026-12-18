# How an order flows through Forkful

This note explains the three mechanisms that keep orders correct when
requests are retried, race each other, or fail halfway: idempotent checkout,
the order state machine, and the transactional outbox.

## 1. Checkout: idempotent, and safe around payment

```mermaid
sequenceDiagram
    participant B as Browser
    participant A as API
    participant DB as Postgres
    participant P as Payment provider
    B->>A: POST /api/orders (Idempotency-Key: k)
    A->>DB: order with key k already exists?
    alt yes (a retry)
        A-->>B: 200 + the original order
    else no
        A->>DB: read cart, price it from the current menu (read-only tx)
        A->>P: charge(total, key k)   ← outside any DB transaction
        A->>DB: BEGIN; cart version unchanged? insert order (UNIQUE customer+key);<br/>empty cart; insert outbox event; COMMIT
        A-->>B: 201 + order
    end
```

- **The client sends a fresh key per attempt.** A network retry reuses it, so
  a lost response can never become two orders. The `UNIQUE (customer_id,
  idempotency_key)` constraint is the final guard: if two requests with the
  same key race, the second insert fails and the API returns the first order.
  `CheckoutTest.concurrentDoubleSubmitsWithOneKeyCreateOneOrder` fires five
  at once and gets exactly one order.
- **Prices come from the database, never from the client,** and are copied
  into `order_items`, so later menu edits don't rewrite past orders.
- **The charge happens outside the database transaction.** A slow provider
  must not hold row locks or a pooled connection. Real providers are
  idempotent per key (Stripe's `Idempotency-Key`), so retrying the charge is
  safe. If the final transaction fails after charging (for example, the cart
  changed concurrently), the charge is refunded.
- **Money is `BigDecimal` with two decimals** (`numeric(10,2)` in Postgres) and
  banker's rounding. Doubles cannot represent 0.10 exactly.

## 2. The order state machine

```mermaid
stateDiagram-v2
    [*] --> PLACED
    PLACED --> ACCEPTED: restaurant
    PLACED --> REJECTED: restaurant (refund)
    PLACED --> CANCELLED: customer (refund)
    ACCEPTED --> PREPARING: restaurant
    PREPARING --> READY: restaurant
    READY --> COMPLETED: restaurant
    COMPLETED --> [*]
    REJECTED --> [*]
    CANCELLED --> [*]
```

A transition is allowed only if **both** the state machine (`OrderStatus.next()`)
and the caller's role permit it. The API returns the moves the current user can
make (`allowedTransitions`), so the UI shows exactly the right buttons. Every
move writes an audit row (`order_status_history`).

`Order` has a `@Version` column. If two staff members click "Accept" and
"Decline" at the same moment, both read version 5. The first update succeeds
and bumps it to 6; the second finds no row at version 5 and gets `409
Conflict` instead of silently overwriting. Carts use the same optimistic
locking, but cart updates set an absolute quantity, which is idempotent, so
the service retries them automatically.

## 3. Transactional outbox → Kafka → WebSocket

"Save the order" and "publish an event" are two systems, and you cannot commit
both atomically. Publishing directly after the commit loses the event if the
process dies in between; publishing before the commit can announce an order
that then rolls back.

The outbox pattern writes the event as a row **in the same transaction** as
the order change, then publishes it separately:

```
transaction { update order; insert into outbox_events }      ← atomic
OutboxRelay (every 300 ms):
    SELECT … WHERE published_at IS NULL … FOR UPDATE SKIP LOCKED
    send to Kafka (key = order id), wait for the ack, set published_at
```

- `FOR UPDATE SKIP LOCKED` lets several instances poll without blocking each
  other or publishing the same rows.
- If Kafka is down, the transaction rolls back and the rows are retried.
  Delivery is **at least once**, so every event has an `eventId` and
  consumers must tolerate duplicates.
- Events are keyed by order id, so all events of one order land in the same
  partition and are consumed in order.

Two consumer groups read the topic and show Kafka's two delivery modes:

| Consumer | Group id | Mode | Why |
|---|---|---|---|
| `pushToBrowsers` | unique per instance | broadcast | each instance must see every event to reach the WebSocket sessions it holds |
| `recordMetrics` | shared `forkful-metrics` | work queue | each event should be counted once across all instances |

The browser side subscribes over STOMP: customers to `/user/queue/orders`,
owners to `/topic/restaurants/{id}/orders`. The JWT is sent in the STOMP
`CONNECT` frame (browsers cannot add headers to the WebSocket handshake), and
every `SUBSCRIBE` is authorized, so an owner cannot listen to someone else's
kitchen.
