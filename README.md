# Forkful

A food ordering platform with a Java 25 / Spring Boot 4 backend and a Next.js 16
frontend. Customers browse restaurants, check out, and follow their order
live; restaurant owners run a real-time kitchen board. The backend focuses on
the hard parts of commerce: idempotent checkout, an explicit order state
machine, concurrency control, and event delivery through a transactional
outbox and Kafka.

![Restaurants](docs/screenshots/home.webp)

| Menu | Checkout | Live tracking | Kitchen board |
|---|---|---|---|
| ![Menu](docs/screenshots/restaurant.webp) | ![Cart](docs/screenshots/cart.webp) | ![Tracking](docs/screenshots/tracking.webp) | ![Kitchen](docs/screenshots/kitchen.webp) |

## Highlights

- **Idempotent checkout.** Every checkout carries an `Idempotency-Key`; a
  retried request returns the original order, and a unique constraint stops
  concurrent duplicates. Payment is charged outside the database transaction
  and refunded if the order cannot be saved.
- **Order state machine.** `PLACED → ACCEPTED → PREPARING → READY → COMPLETED`
  (or rejected / cancelled with a refund). Each transition is checked against
  both the state machine and the caller's role, audited, and protected by
  optimistic locking so two staff members cannot both act on one order.
- **Transactional outbox → Kafka → WebSocket.** Order events are written in the
  same transaction as the change, relayed to Kafka with `FOR UPDATE SKIP
  LOCKED`, and pushed to browsers over STOMP. Owners see new orders and
  customers see status changes within moments, with no polling.
- **Correct money and concurrency.** Prices are recomputed on the server with
  `BigDecimal`; carts use `@Version` optimistic locking with automatic retry of
  idempotent updates.
- **Security.** Three roles with URL rules and `@PreAuthorize`; short-lived JWT
  access tokens kept in memory; rotating refresh tokens in an httpOnly,
  `SameSite=Strict` cookie, where reusing an old token revokes the whole
  session family; authorization on every WebSocket subscription.
- **Server-rendered storefront.** Restaurant pages are React Server Components
  cached with Next.js `"use cache"`, on top of Spring's Redis cache.
- **Observability.** Micrometer metrics (business and technical) scraped by
  Prometheus, with a provisioned Grafana dashboard: orders, declined payments,
  checkout p95, per-endpoint latency, Kafka consumer lag, JVM and connection
  pool.

See [docs/order-flow.md](docs/order-flow.md) for the design of checkout, the
state machine and the outbox, with diagrams.

## Architecture

```mermaid
flowchart LR
    B[Browser] -- "pages + /api (proxied)" --> W[Next.js<br/>Server Components]
    B -- "STOMP over WebSocket" --> A
    W -- "REST (JWT)" --> A[Spring Boot API]
    A --> P[(PostgreSQL<br/>Flyway)]
    A --> R[(Redis<br/>cache)]
    A -- "outbox relay" --> K[[Kafka]]
    K -- "consumer: push" --> A
    K -- "consumer: metrics" --> A
    A -- "/actuator/prometheus" --> M[Prometheus] --> G[Grafana]
```

| | Technology |
|---|---|
| Backend | Java 25, Spring Boot 4.2 (Web MVC, Security, Data JPA, WebSocket, Kafka, Cache, Actuator), Hibernate 7, Flyway, springdoc-openapi, virtual threads |
| Data and messaging | PostgreSQL 17, Redis 8, Kafka 4 (KRaft, no ZooKeeper) |
| Frontend | Next.js 16 (App Router, Cache Components), React 19, TypeScript, Tailwind CSS 4, TanStack Query, STOMP.js |
| Testing | JUnit 5 + Testcontainers (real Postgres, Kafka, Redis), Playwright |
| Operations | Docker (layered Spring Boot image, Next.js standalone image), Docker Compose, Prometheus, Grafana, GitHub Actions |

## Run it

Requirements: Docker, plus JDK 17+ and Node 22 with pnpm for local
development (Gradle downloads JDK 25 automatically).

**Everything in containers:**

```bash
docker compose --profile app up --build -d
```

Open <http://localhost:3000>. Demo accounts (password `forkful-demo`):

| Account | Role |
|---|---|
| `diner@forkful.dev` | customer |
| `li@forkful.dev`, `marco@forkful.dev`, `sofia@forkful.dev` | restaurant owners |
| `admin@forkful.dev` | admin |

Grafana is at <http://localhost:3001>, Prometheus at <http://localhost:9095>,
and the API docs at <http://localhost:8080/api/docs/ui>.

**Local development:**

```bash
docker compose up -d                                   # Postgres, Redis, Kafka, Prometheus, Grafana
cd backend && ./gradlew bootRun --args=--spring.profiles.active=demo
cd web && pnpm install && pnpm dev
```

`./gradlew bootTestRun` instead starts the backend with its own throwaway
containers through Testcontainers.

## Tests

```bash
cd backend && ./gradlew test          # 26 integration tests, needs Docker
cd web && pnpm exec playwright test   # end-to-end, against the running stack
```

The backend tests run the real application against Postgres, Kafka and Redis
in containers, over real HTTP and WebSocket connections. They cover:

- refresh-token rotation and reuse detection
- exact decimal pricing
- concurrent cart edits with no lost updates
- five simultaneous checkouts with one key creating one order
- declined payments
- every state-machine rule and role permission
- concurrent accept/reject (exactly one wins)
- refunds and reviews
- Redis caching and eviction
- the full outbox → Kafka → WebSocket path, including a forbidden subscription

The Playwright suite drives two browsers: a customer orders, and the owner
accepts in another session while the customer's page updates live.

CI runs backend tests, web lint/typecheck/build, the end-to-end suite, and a
container build plus smoke test on every push.

![Grafana](docs/screenshots/grafana.webp)

## Project layout

```text
backend/src/main/java/dev/forkful/
  auth/         users, JWT + rotating refresh tokens
  restaurant/   catalog, owner menu management, Redis-cached pages
  cart/         cart with optimistic locking, server-side pricing
  order/        checkout, state machine, payment gateway port (mock)
  outbox/       transactional outbox and Kafka relay
  realtime/     STOMP auth + Kafka consumers that push to browsers
  review/       ratings for completed orders
  config/       security, cache, Kafka, WebSocket, OpenAPI
backend/src/main/resources/db/migration/   Flyway SQL
web/src/app/    pages (/, /r/[slug], /cart, /orders, /owner)
web/src/lib/    API client, auth, STOMP hook, server-side data
deploy/         Prometheus config and Grafana provisioning
docs/           design notes and screenshots
```

## Trade-offs and next steps

- **Payments are mocked** behind a `PaymentGateway` port; a Stripe adapter
  (test mode, webhooks for asynchronous confirmation) would plug in there.
- **The WebSocket broker is in-memory.** It works across instances because
  every instance consumes Kafka in its own group, but a dedicated broker
  relay (RabbitMQ STOMP) would offload connection handling at scale.
- **Delivery logistics** (couriers, location-based search with PostGIS) are
  out of scope.
