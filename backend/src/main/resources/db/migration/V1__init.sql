-- Accounts --------------------------------------------------------------
CREATE TABLE users (
    id            uuid PRIMARY KEY,
    email         text        NOT NULL UNIQUE,
    password_hash text        NOT NULL,
    full_name     text        NOT NULL,
    role          text        NOT NULL CHECK (role IN ('CUSTOMER', 'OWNER', 'ADMIN')),
    created_at    timestamptz NOT NULL DEFAULT now()
);

-- Refresh tokens rotate on every use. All tokens descended from one login
-- share a family; reusing a revoked token revokes the whole family.
CREATE TABLE refresh_tokens (
    id          uuid PRIMARY KEY,
    user_id     uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    family_id   uuid        NOT NULL,
    token_hash  text        NOT NULL UNIQUE,
    expires_at  timestamptz NOT NULL,
    revoked_at  timestamptz,
    created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX refresh_tokens_family_idx ON refresh_tokens (family_id);

-- Catalog ---------------------------------------------------------------
CREATE TABLE restaurants (
    id           uuid PRIMARY KEY,
    owner_id     uuid          NOT NULL REFERENCES users (id),
    slug         text          NOT NULL UNIQUE,
    name         text          NOT NULL,
    cuisine      text          NOT NULL,
    description  text          NOT NULL DEFAULT '',
    address      text          NOT NULL,
    image_url    text,
    is_open      boolean       NOT NULL DEFAULT true,
    prep_minutes int           NOT NULL DEFAULT 20 CHECK (prep_minutes > 0),
    delivery_fee numeric(10,2) NOT NULL DEFAULT 0 CHECK (delivery_fee >= 0),
    rating_sum   int           NOT NULL DEFAULT 0,
    rating_count int           NOT NULL DEFAULT 0,
    created_at   timestamptz   NOT NULL DEFAULT now()
);
CREATE INDEX restaurants_owner_idx ON restaurants (owner_id);
CREATE INDEX restaurants_cuisine_idx ON restaurants (cuisine);

CREATE TABLE menu_items (
    id            uuid PRIMARY KEY,
    restaurant_id uuid          NOT NULL REFERENCES restaurants (id) ON DELETE CASCADE,
    category      text          NOT NULL,
    name          text          NOT NULL,
    description   text          NOT NULL DEFAULT '',
    price         numeric(10,2) NOT NULL CHECK (price >= 0),
    image_url     text,
    available     boolean       NOT NULL DEFAULT true,
    position      int           NOT NULL DEFAULT 0,
    created_at    timestamptz   NOT NULL DEFAULT now()
);
CREATE INDEX menu_items_restaurant_idx ON menu_items (restaurant_id, position);

-- Cart: one per customer, holding items from a single restaurant. The
-- version column gives optimistic locking against concurrent edits.
CREATE TABLE carts (
    id            uuid PRIMARY KEY,
    customer_id   uuid        NOT NULL UNIQUE REFERENCES users (id) ON DELETE CASCADE,
    restaurant_id uuid        REFERENCES restaurants (id) ON DELETE SET NULL,
    version       bigint      NOT NULL DEFAULT 0,
    updated_at    timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE cart_items (
    cart_id      uuid NOT NULL REFERENCES carts (id) ON DELETE CASCADE,
    menu_item_id uuid NOT NULL REFERENCES menu_items (id) ON DELETE CASCADE,
    quantity     int  NOT NULL CHECK (quantity BETWEEN 1 AND 99),
    PRIMARY KEY (cart_id, menu_item_id)
);

-- Orders ----------------------------------------------------------------
CREATE TABLE orders (
    id                uuid PRIMARY KEY,
    customer_id       uuid          NOT NULL REFERENCES users (id),
    restaurant_id     uuid          NOT NULL REFERENCES restaurants (id),
    status            text          NOT NULL,
    subtotal          numeric(10,2) NOT NULL,
    delivery_fee      numeric(10,2) NOT NULL,
    tax               numeric(10,2) NOT NULL,
    total             numeric(10,2) NOT NULL,
    payment_reference text          NOT NULL,
    idempotency_key   text          NOT NULL,
    delivery_address  text          NOT NULL,
    note              text,
    version           bigint        NOT NULL DEFAULT 0,
    created_at        timestamptz   NOT NULL DEFAULT now(),
    updated_at        timestamptz   NOT NULL DEFAULT now(),
    -- Retrying checkout with the same key can never create a second order.
    CONSTRAINT orders_idempotency_key UNIQUE (customer_id, idempotency_key)
);
CREATE INDEX orders_customer_idx ON orders (customer_id, created_at DESC);
CREATE INDEX orders_restaurant_status_idx ON orders (restaurant_id, status, created_at DESC);

-- Line items are a snapshot: later menu price changes never alter old orders.
CREATE TABLE order_items (
    id           uuid PRIMARY KEY,
    order_id     uuid          NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    menu_item_id uuid          NOT NULL,
    name         text          NOT NULL,
    unit_price   numeric(10,2) NOT NULL,
    quantity     int           NOT NULL CHECK (quantity > 0),
    line_total   numeric(10,2) NOT NULL
);
CREATE INDEX order_items_order_idx ON order_items (order_id);

CREATE TABLE order_status_history (
    id          bigserial PRIMARY KEY,
    order_id    uuid        NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    from_status text,
    to_status   text        NOT NULL,
    changed_by  uuid        NOT NULL REFERENCES users (id),
    changed_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX order_status_history_order_idx ON order_status_history (order_id, id);

CREATE TABLE reviews (
    id            uuid PRIMARY KEY,
    order_id      uuid        NOT NULL UNIQUE REFERENCES orders (id) ON DELETE CASCADE,
    restaurant_id uuid        NOT NULL REFERENCES restaurants (id) ON DELETE CASCADE,
    customer_id   uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    rating        int         NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment       text        NOT NULL DEFAULT '',
    created_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX reviews_restaurant_idx ON reviews (restaurant_id, created_at DESC);

-- Transactional outbox: events are written in the same transaction as the
-- change they describe, then relayed to Kafka by a poller.
CREATE TABLE outbox_events (
    id             uuid PRIMARY KEY,
    aggregate_type text        NOT NULL,
    aggregate_id   uuid        NOT NULL,
    event_type     text        NOT NULL,
    payload        jsonb       NOT NULL,
    created_at     timestamptz NOT NULL DEFAULT now(),
    published_at   timestamptz
);
CREATE INDEX outbox_unpublished_idx ON outbox_events (created_at) WHERE published_at IS NULL;
