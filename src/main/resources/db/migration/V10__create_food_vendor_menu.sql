-- ============================================================
-- Food vendor menu (catalog): categories -> items -> variants (portion / pack size).
-- Items carry an MRP and a selling price (discount shown to customers), a stock flag that vendors can
-- toggle instantly, and an optional public photo stored in Cloudinary.
-- ============================================================

CREATE TABLE menu_categories (
    id             UUID                     NOT NULL,
    vendor_id      UUID                     NOT NULL,
    name           VARCHAR(100)             NOT NULL,
    -- lower-cased, whitespace-collapsed name used for the per-vendor uniqueness check
    name_key       VARCHAR(100)             NOT NULL,
    description    VARCHAR(300),
    display_order  INTEGER                  NOT NULL DEFAULT 0,
    active         BOOLEAN                  NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    version        BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_menu_categories PRIMARY KEY (id),
    CONSTRAINT uk_menu_categories_vendor_name UNIQUE (vendor_id, name_key),
    CONSTRAINT fk_menu_categories_vendor FOREIGN KEY (vendor_id) REFERENCES food_vendors (id) ON DELETE CASCADE
);

CREATE INDEX idx_menu_categories_vendor ON menu_categories (vendor_id, display_order);

CREATE TABLE menu_items (
    id                   UUID                     NOT NULL,
    vendor_id            UUID                     NOT NULL,
    category_id          UUID                     NOT NULL,
    name                 VARCHAR(150)             NOT NULL,
    description          VARCHAR(500),
    food_type            VARCHAR(10)              NOT NULL,
    price                NUMERIC(10, 2)           NOT NULL,
    mrp                  NUMERIC(10, 2),
    serves               INTEGER,
    preparation_minutes  INTEGER,
    tags                 VARCHAR(300),
    bestseller           BOOLEAN                  NOT NULL DEFAULT FALSE,
    recommended          BOOLEAN                  NOT NULL DEFAULT FALSE,
    in_stock             BOOLEAN                  NOT NULL DEFAULT TRUE,
    active               BOOLEAN                  NOT NULL DEFAULT TRUE,
    display_order        INTEGER                  NOT NULL DEFAULT 0,
    image_file_id        UUID,
    image_url            VARCHAR(1000),
    created_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    version              BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_menu_items PRIMARY KEY (id),
    CONSTRAINT fk_menu_items_vendor FOREIGN KEY (vendor_id) REFERENCES food_vendors (id) ON DELETE CASCADE,
    CONSTRAINT fk_menu_items_category FOREIGN KEY (category_id) REFERENCES menu_categories (id),
    CONSTRAINT fk_menu_items_image FOREIGN KEY (image_file_id) REFERENCES stored_files (id),
    CONSTRAINT ck_menu_items_price CHECK (price >= 0),
    CONSTRAINT ck_menu_items_mrp CHECK (mrp IS NULL OR mrp >= price)
);

CREATE INDEX idx_menu_items_vendor ON menu_items (vendor_id, active);
CREATE INDEX idx_menu_items_category ON menu_items (category_id, display_order);

CREATE TABLE menu_item_variants (
    id             UUID                     NOT NULL,
    item_id        UUID                     NOT NULL,
    name           VARCHAR(60)              NOT NULL,
    price          NUMERIC(10, 2)           NOT NULL,
    mrp            NUMERIC(10, 2),
    in_stock       BOOLEAN                  NOT NULL DEFAULT TRUE,
    default_variant BOOLEAN                 NOT NULL DEFAULT FALSE,
    display_order  INTEGER                  NOT NULL DEFAULT 0,
    CONSTRAINT pk_menu_item_variants PRIMARY KEY (id),
    CONSTRAINT fk_menu_item_variants_item FOREIGN KEY (item_id) REFERENCES menu_items (id) ON DELETE CASCADE,
    CONSTRAINT ck_menu_item_variants_price CHECK (price >= 0),
    CONSTRAINT ck_menu_item_variants_mrp CHECK (mrp IS NULL OR mrp >= price)
);

CREATE INDEX idx_menu_item_variants_item ON menu_item_variants (item_id);

-- Nearby outlet lookup (bounding box on coordinates)
CREATE INDEX idx_food_vendors_location ON food_vendors (verification_status, latitude, longitude);

