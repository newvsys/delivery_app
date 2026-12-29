-- ============================================================
-- Grocery catalog and inventory of fulfilment centers (dark stores), Instamart style:
-- categories (one level of subcategories) -> products (SKUs with pack size, MRP / selling price, stock on hand).
-- ============================================================

CREATE TABLE grocery_categories (
    id             UUID                     NOT NULL,
    center_id      UUID                     NOT NULL,
    parent_id      UUID,
    name           VARCHAR(100)             NOT NULL,
    -- lower-cased, whitespace-collapsed name used for the per-center uniqueness check
    name_key       VARCHAR(100)             NOT NULL,
    description    VARCHAR(300),
    display_order  INTEGER                  NOT NULL DEFAULT 0,
    active         BOOLEAN                  NOT NULL DEFAULT TRUE,
    image_file_id  UUID,
    image_url      VARCHAR(1000),
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    version        BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_grocery_categories PRIMARY KEY (id),
    CONSTRAINT uk_grocery_categories_center_name UNIQUE (center_id, name_key),
    CONSTRAINT fk_grocery_categories_center FOREIGN KEY (center_id) REFERENCES fulfilment_centers (id) ON DELETE CASCADE,
    CONSTRAINT fk_grocery_categories_parent FOREIGN KEY (parent_id) REFERENCES grocery_categories (id),
    CONSTRAINT fk_grocery_categories_image FOREIGN KEY (image_file_id) REFERENCES stored_files (id)
);

CREATE INDEX idx_grocery_categories_center ON grocery_categories (center_id, display_order);
CREATE INDEX idx_grocery_categories_parent ON grocery_categories (parent_id);

CREATE TABLE grocery_products (
    id                   UUID                     NOT NULL,
    center_id            UUID                     NOT NULL,
    category_id          UUID                     NOT NULL,
    name                 VARCHAR(150)             NOT NULL,
    brand                VARCHAR(100),
    description          VARCHAR(1000),
    sku                  VARCHAR(40)              NOT NULL,
    barcode              VARCHAR(20),
    quantity_value       NUMERIC(10, 3)           NOT NULL,
    unit                 VARCHAR(10)              NOT NULL,
    storage_type         VARCHAR(10)              NOT NULL,
    food_type            VARCHAR(10),
    price                NUMERIC(10, 2)           NOT NULL,
    mrp                  NUMERIC(10, 2),
    stock_quantity       INTEGER                  NOT NULL DEFAULT 0,
    low_stock_threshold  INTEGER                  NOT NULL DEFAULT 5,
    max_per_order        INTEGER,
    tags                 VARCHAR(300),
    active               BOOLEAN                  NOT NULL DEFAULT TRUE,
    display_order        INTEGER                  NOT NULL DEFAULT 0,
    image_file_id        UUID,
    image_url            VARCHAR(1000),
    created_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    version              BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_grocery_products PRIMARY KEY (id),
    CONSTRAINT uk_grocery_products_center_sku UNIQUE (center_id, sku),
    CONSTRAINT fk_grocery_products_center FOREIGN KEY (center_id) REFERENCES fulfilment_centers (id) ON DELETE CASCADE,
    CONSTRAINT fk_grocery_products_category FOREIGN KEY (category_id) REFERENCES grocery_categories (id),
    CONSTRAINT fk_grocery_products_image FOREIGN KEY (image_file_id) REFERENCES stored_files (id),
    CONSTRAINT ck_grocery_products_price CHECK (price >= 0),
    CONSTRAINT ck_grocery_products_mrp CHECK (mrp IS NULL OR mrp >= price),
    CONSTRAINT ck_grocery_products_stock CHECK (stock_quantity >= 0),
    CONSTRAINT ck_grocery_products_quantity CHECK (quantity_value > 0)
);

CREATE INDEX idx_grocery_products_center_category ON grocery_products (center_id, category_id);
CREATE INDEX idx_grocery_products_center_active ON grocery_products (center_id, active);

-- Serviceable-store lookup (bounding box on coordinates)
CREATE INDEX idx_fulfilment_centers_location ON fulfilment_centers (verification_status, latitude, longitude);

