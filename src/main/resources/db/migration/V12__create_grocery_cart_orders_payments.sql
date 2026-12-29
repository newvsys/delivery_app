-- ============================================================
-- Instant grocery ordering (Instamart style): customer cart -> checkout -> order with item snapshots ->
-- online payment via Razorpay (or cash on delivery).
-- ============================================================

-- One cart per customer; all products of a cart come from one fulfilment center (dark store)
CREATE TABLE grocery_carts (
    id           UUID                     NOT NULL,
    customer_id  UUID                     NOT NULL,
    center_id    UUID,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    version      BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_grocery_carts PRIMARY KEY (id),
    CONSTRAINT uk_grocery_carts_customer UNIQUE (customer_id),
    CONSTRAINT fk_grocery_carts_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE CASCADE,
    CONSTRAINT fk_grocery_carts_center FOREIGN KEY (center_id) REFERENCES fulfilment_centers (id) ON DELETE SET NULL
);

CREATE TABLE grocery_cart_items (
    id          UUID                     NOT NULL,
    cart_id     UUID                     NOT NULL,
    product_id  UUID                     NOT NULL,
    quantity    INTEGER                  NOT NULL,
    added_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_grocery_cart_items PRIMARY KEY (id),
    CONSTRAINT uk_grocery_cart_items_product UNIQUE (cart_id, product_id),
    CONSTRAINT fk_grocery_cart_items_cart FOREIGN KEY (cart_id) REFERENCES grocery_carts (id) ON DELETE CASCADE,
    CONSTRAINT fk_grocery_cart_items_product FOREIGN KEY (product_id) REFERENCES grocery_products (id) ON DELETE CASCADE,
    CONSTRAINT ck_grocery_cart_items_quantity CHECK (quantity > 0)
);

CREATE TABLE grocery_orders (
    id                   UUID                     NOT NULL,
    order_number         VARCHAR(20)              NOT NULL,
    customer_id          UUID                     NOT NULL,
    center_id            UUID                     NOT NULL,
    status               VARCHAR(30)              NOT NULL,
    payment_method       VARCHAR(20)              NOT NULL,
    payment_status       VARCHAR(20)              NOT NULL,
    item_count           INTEGER                  NOT NULL,
    item_total           NUMERIC(10, 2)           NOT NULL,
    mrp_total            NUMERIC(10, 2)           NOT NULL,
    delivery_fee         NUMERIC(10, 2)           NOT NULL,
    handling_fee         NUMERIC(10, 2)           NOT NULL,
    total_amount         NUMERIC(10, 2)           NOT NULL,
    -- delivery address snapshot (the saved address may change or be deleted later)
    delivery_name        VARCHAR(100)             NOT NULL,
    delivery_phone       VARCHAR(20),
    address_line1        VARCHAR(200)             NOT NULL,
    address_line2        VARCHAR(200),
    landmark             VARCHAR(100),
    city                 VARCHAR(100)             NOT NULL,
    state                VARCHAR(100)             NOT NULL,
    postal_code          VARCHAR(10)              NOT NULL,
    latitude             NUMERIC(9, 6)            NOT NULL,
    longitude            NUMERIC(9, 6)            NOT NULL,
    customer_note        VARCHAR(300),
    cancel_reason        VARCHAR(300),
    cancelled_by         VARCHAR(20),
    payment_expires_at   TIMESTAMP WITH TIME ZONE,
    placed_at            TIMESTAMP WITH TIME ZONE,
    paid_at              TIMESTAMP WITH TIME ZONE,
    cancelled_at         TIMESTAMP WITH TIME ZONE,
    created_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    version              BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_grocery_orders PRIMARY KEY (id),
    CONSTRAINT uk_grocery_orders_number UNIQUE (order_number),
    CONSTRAINT fk_grocery_orders_customer FOREIGN KEY (customer_id) REFERENCES customers (id),
    CONSTRAINT fk_grocery_orders_center FOREIGN KEY (center_id) REFERENCES fulfilment_centers (id),
    CONSTRAINT ck_grocery_orders_total CHECK (total_amount >= 0)
);

CREATE INDEX idx_grocery_orders_customer ON grocery_orders (customer_id, created_at);
CREATE INDEX idx_grocery_orders_center_status ON grocery_orders (center_id, status);
CREATE INDEX idx_grocery_orders_payment_expiry ON grocery_orders (status, payment_expires_at);

CREATE TABLE grocery_order_items (
    id           UUID            NOT NULL,
    order_id     UUID            NOT NULL,
    line_number  INTEGER         NOT NULL,
    -- null once the product is deleted from the catalog; the snapshot columns keep the details
    product_id   UUID,
    sku          VARCHAR(40)     NOT NULL,
    product_name VARCHAR(150)    NOT NULL,
    brand        VARCHAR(100),
    pack_size    VARCHAR(30)     NOT NULL,
    image_url    VARCHAR(1000),
    unit_price   NUMERIC(10, 2)  NOT NULL,
    unit_mrp     NUMERIC(10, 2)  NOT NULL,
    quantity     INTEGER         NOT NULL,
    line_total   NUMERIC(10, 2)  NOT NULL,
    CONSTRAINT pk_grocery_order_items PRIMARY KEY (id),
    CONSTRAINT uk_grocery_order_items_line UNIQUE (order_id, line_number),
    CONSTRAINT fk_grocery_order_items_order FOREIGN KEY (order_id) REFERENCES grocery_orders (id) ON DELETE CASCADE,
    CONSTRAINT fk_grocery_order_items_product FOREIGN KEY (product_id) REFERENCES grocery_products (id) ON DELETE SET NULL,
    CONSTRAINT ck_grocery_order_items_quantity CHECK (quantity > 0)
);

-- One row per Razorpay order (payment attempt session) of a grocery order
CREATE TABLE payments (
    id                    UUID                     NOT NULL,
    order_id              UUID                     NOT NULL,
    provider              VARCHAR(20)              NOT NULL,
    provider_order_id     VARCHAR(50)              NOT NULL,
    provider_payment_id   VARCHAR(50),
    amount                NUMERIC(10, 2)           NOT NULL,
    currency              VARCHAR(3)               NOT NULL,
    status                VARCHAR(20)              NOT NULL,
    failure_code          VARCHAR(100),
    failure_reason        VARCHAR(500),
    refund_id             VARCHAR(50),
    paid_at               TIMESTAMP WITH TIME ZONE,
    refunded_at           TIMESTAMP WITH TIME ZONE,
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    version               BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_payments PRIMARY KEY (id),
    CONSTRAINT uk_payments_provider_order UNIQUE (provider_order_id),
    CONSTRAINT uk_payments_provider_payment UNIQUE (provider_payment_id),
    CONSTRAINT fk_payments_order FOREIGN KEY (order_id) REFERENCES grocery_orders (id) ON DELETE CASCADE
);

CREATE INDEX idx_payments_order ON payments (order_id);

