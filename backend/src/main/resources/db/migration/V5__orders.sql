CREATE TABLE orders (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id),
    status     VARCHAR(20) NOT NULL,
    total      BIGINT      NOT NULL,
    currency   VARCHAR(3)  NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_orders_status CHECK (status IN ('NEW', 'PENDING_PAYMENT', 'PAID', 'FAILED', 'CANCELLED')),
    CONSTRAINT ck_orders_total CHECK (total > 0)
);

CREATE INDEX idx_orders_user_created ON orders (user_id, created_at DESC);

CREATE TABLE order_items (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id     BIGINT       NOT NULL REFERENCES orders (id),
    product_id   BIGINT       NOT NULL REFERENCES products (id),
    product_name VARCHAR(255) NOT NULL,
    unit_price   BIGINT       NOT NULL,
    quantity     INTEGER      NOT NULL,
    line_total   BIGINT       NOT NULL,
    CONSTRAINT uq_order_items_order_product UNIQUE (order_id, product_id),
    CONSTRAINT ck_order_items_unit_price CHECK (unit_price > 0),
    CONSTRAINT ck_order_items_quantity CHECK (quantity > 0),
    CONSTRAINT ck_order_items_line_total CHECK (line_total = unit_price * quantity)
);

CREATE INDEX idx_order_items_product ON order_items (product_id);
