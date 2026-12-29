-- ============================================================
-- Food ordering (Swiggy / Zomato style), kept completely separate from grocery ordering:
-- own cart (one restaurant per cart), own orders with item snapshots, restaurant accept / ready flow and its own
-- rider delivery flow. A food order is always picked up and delivered on its own - never together with grocery.
-- ============================================================

-- One food cart per customer (independent of the grocery cart); all dishes come from one food vendor
CREATE TABLE food_carts (
    id           UUID                     NOT NULL,
    customer_id  UUID                     NOT NULL,
    vendor_id    UUID,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    version      BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_food_carts PRIMARY KEY (id),
    CONSTRAINT uk_food_carts_customer UNIQUE (customer_id),
    CONSTRAINT fk_food_carts_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE CASCADE,
    CONSTRAINT fk_food_carts_vendor FOREIGN KEY (vendor_id) REFERENCES food_vendors (id) ON DELETE SET NULL
);

CREATE TABLE food_cart_items (
    id            UUID                     NOT NULL,
    cart_id       UUID                     NOT NULL,
    menu_item_id  UUID                     NOT NULL,
    -- null for dishes without variants
    variant_id    UUID,
    quantity      INTEGER                  NOT NULL,
    added_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_food_cart_items PRIMARY KEY (id),
    CONSTRAINT fk_food_cart_items_cart FOREIGN KEY (cart_id) REFERENCES food_carts (id) ON DELETE CASCADE,
    CONSTRAINT fk_food_cart_items_item FOREIGN KEY (menu_item_id) REFERENCES menu_items (id) ON DELETE CASCADE,
    CONSTRAINT fk_food_cart_items_variant FOREIGN KEY (variant_id) REFERENCES menu_item_variants (id) ON DELETE CASCADE,
    CONSTRAINT ck_food_cart_items_quantity CHECK (quantity > 0)
);

CREATE INDEX idx_food_cart_items_cart ON food_cart_items (cart_id);

CREATE TABLE food_orders (
    id                       UUID                     NOT NULL,
    order_number             VARCHAR(20)              NOT NULL,
    customer_id              UUID                     NOT NULL,
    vendor_id                UUID                     NOT NULL,
    status                   VARCHAR(30)              NOT NULL,
    payment_method           VARCHAR(20)              NOT NULL,
    payment_status           VARCHAR(20)              NOT NULL,
    item_count               INTEGER                  NOT NULL,
    item_total               NUMERIC(10, 2)           NOT NULL,
    packaging_charge         NUMERIC(10, 2)           NOT NULL,
    delivery_fee             NUMERIC(10, 2)           NOT NULL,
    platform_fee             NUMERIC(10, 2)           NOT NULL,
    total_amount             NUMERIC(10, 2)           NOT NULL,
    -- delivery address snapshot
    delivery_name            VARCHAR(100)             NOT NULL,
    delivery_phone           VARCHAR(20),
    address_line1            VARCHAR(200)             NOT NULL,
    address_line2            VARCHAR(200),
    landmark                 VARCHAR(100),
    city                     VARCHAR(100)             NOT NULL,
    state                    VARCHAR(100)             NOT NULL,
    postal_code              VARCHAR(10)              NOT NULL,
    latitude                 NUMERIC(9, 6)            NOT NULL,
    longitude                NUMERIC(9, 6)            NOT NULL,
    customer_note            VARCHAR(300),
    cancel_reason            VARCHAR(300),
    cancelled_by             VARCHAR(20),
    payment_expires_at       TIMESTAMP WITH TIME ZONE,
    placed_at                TIMESTAMP WITH TIME ZONE,
    paid_at                  TIMESTAMP WITH TIME ZONE,
    cancelled_at             TIMESTAMP WITH TIME ZONE,
    -- last-mile delivery (one rider, this order only)
    delivery_person_id       UUID,
    delivery_otp             VARCHAR(6),
    delivery_otp_attempts    INTEGER                  NOT NULL DEFAULT 0,
    delivery_distance_km     NUMERIC(6, 2),
    rider_payout             NUMERIC(10, 2),
    delivery_failure_reason  VARCHAR(300),
    accepted_at              TIMESTAMP WITH TIME ZONE,
    estimated_ready_at       TIMESTAMP WITH TIME ZONE,
    ready_at                 TIMESTAMP WITH TIME ZONE,
    assigned_at              TIMESTAMP WITH TIME ZONE,
    picked_up_at             TIMESTAMP WITH TIME ZONE,
    arrived_at               TIMESTAMP WITH TIME ZONE,
    delivered_at             TIMESTAMP WITH TIME ZONE,
    created_at               TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at               TIMESTAMP WITH TIME ZONE NOT NULL,
    version                  BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_food_orders PRIMARY KEY (id),
    CONSTRAINT uk_food_orders_number UNIQUE (order_number),
    CONSTRAINT fk_food_orders_customer FOREIGN KEY (customer_id) REFERENCES customers (id),
    CONSTRAINT fk_food_orders_vendor FOREIGN KEY (vendor_id) REFERENCES food_vendors (id),
    CONSTRAINT fk_food_orders_delivery_person FOREIGN KEY (delivery_person_id) REFERENCES delivery_persons (id),
    CONSTRAINT ck_food_orders_total CHECK (total_amount >= 0)
);

CREATE INDEX idx_food_orders_customer ON food_orders (customer_id, created_at);
CREATE INDEX idx_food_orders_vendor_status ON food_orders (vendor_id, status);
CREATE INDEX idx_food_orders_payment_expiry ON food_orders (status, payment_expires_at);
CREATE INDEX idx_food_orders_delivery_person ON food_orders (delivery_person_id, status);
CREATE INDEX idx_food_orders_dispatch ON food_orders (status, delivery_person_id);

CREATE TABLE food_order_items (
    id            UUID            NOT NULL,
    order_id      UUID            NOT NULL,
    line_number   INTEGER         NOT NULL,
    -- null once the dish is deleted from the menu; the snapshot columns keep the details
    menu_item_id  UUID,
    variant_id    UUID,
    item_name     VARCHAR(150)    NOT NULL,
    variant_name  VARCHAR(60),
    food_type     VARCHAR(10)     NOT NULL,
    image_url     VARCHAR(1000),
    unit_price    NUMERIC(10, 2)  NOT NULL,
    quantity      INTEGER         NOT NULL,
    line_total    NUMERIC(10, 2)  NOT NULL,
    CONSTRAINT pk_food_order_items PRIMARY KEY (id),
    CONSTRAINT uk_food_order_items_line UNIQUE (order_id, line_number),
    CONSTRAINT fk_food_order_items_order FOREIGN KEY (order_id) REFERENCES food_orders (id) ON DELETE CASCADE,
    CONSTRAINT fk_food_order_items_item FOREIGN KEY (menu_item_id) REFERENCES menu_items (id) ON DELETE SET NULL,
    CONSTRAINT ck_food_order_items_quantity CHECK (quantity > 0)
);

-- Payments belong to exactly one grocery order or one food order
ALTER TABLE payments ALTER COLUMN order_id DROP NOT NULL;
ALTER TABLE payments ADD COLUMN food_order_id UUID;
ALTER TABLE payments ADD CONSTRAINT fk_payments_food_order
    FOREIGN KEY (food_order_id) REFERENCES food_orders (id) ON DELETE CASCADE;
ALTER TABLE payments ADD CONSTRAINT ck_payments_one_order
    CHECK ((order_id IS NOT NULL AND food_order_id IS NULL) OR (order_id IS NULL AND food_order_id IS NOT NULL));
CREATE INDEX idx_payments_food_order ON payments (food_order_id);


