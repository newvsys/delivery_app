-- ============================================================
-- Merchants: food vendors (food delivery) and grocery fulfilment centers / dark stores (instant grocery).
-- Authentication lives in "users" (roles FOOD_VENDOR / FULFILMENT_CENTER); one account per outlet / center.
-- ============================================================

-- ------------------------------------------------------------
-- Food vendors: restaurants, cloud kitchens, cafes, ...
-- ------------------------------------------------------------
CREATE TABLE food_vendors (
    id                        UUID                     NOT NULL,
    user_id                   UUID                     NOT NULL,
    outlet_name               VARCHAR(150)             NOT NULL,
    vendor_type               VARCHAR(30)              NOT NULL,
    food_preference           VARCHAR(20)              NOT NULL,
    cuisines                  VARCHAR(500)             NOT NULL,
    avg_preparation_minutes   INTEGER                  NOT NULL,
    min_order_amount          NUMERIC(10, 2),
    packaging_charge          NUMERIC(10, 2),
    legal_name                VARCHAR(150)             NOT NULL,
    business_type             VARCHAR(30)              NOT NULL,
    gstin                     VARCHAR(15),
    pan                       VARCHAR(10)              NOT NULL,
    fssai_licence_number      VARCHAR(14)              NOT NULL,
    fssai_licence_expires_on  DATE                     NOT NULL,
    address_line1             VARCHAR(200)             NOT NULL,
    address_line2             VARCHAR(200),
    city                      VARCHAR(100)             NOT NULL,
    state                     VARCHAR(100)             NOT NULL,
    postal_code               VARCHAR(10)              NOT NULL,
    country_code              VARCHAR(2)               NOT NULL DEFAULT 'IN',
    latitude                  NUMERIC(9, 6)            NOT NULL,
    longitude                 NUMERIC(9, 6)            NOT NULL,
    opening_time              TIME,
    closing_time              TIME,
    bank_account_holder_name  VARCHAR(100),
    bank_account_number       VARCHAR(34),
    bank_ifsc                 VARCHAR(11),
    accepting_orders          BOOLEAN                  NOT NULL DEFAULT FALSE,
    verification_status       VARCHAR(30)              NOT NULL,
    verification_note         VARCHAR(500),
    verified_at               TIMESTAMP WITH TIME ZONE,
    verified_by               UUID,
    terms_accepted_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at                TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at                TIMESTAMP WITH TIME ZONE NOT NULL,
    version                   BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_food_vendors PRIMARY KEY (id),
    CONSTRAINT uk_food_vendors_user UNIQUE (user_id),
    CONSTRAINT uk_food_vendors_fssai UNIQUE (fssai_licence_number),
    CONSTRAINT fk_food_vendors_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_food_vendors_status ON food_vendors (verification_status);
CREATE INDEX idx_food_vendors_city ON food_vendors (city, accepting_orders);

CREATE TABLE food_vendor_documents (
    id                UUID                     NOT NULL,
    vendor_id         UUID                     NOT NULL,
    document_type     VARCHAR(40)              NOT NULL,
    document_number   VARCHAR(50),
    file_url          VARCHAR(1000)            NOT NULL,
    expires_on        DATE,
    status            VARCHAR(20)              NOT NULL,
    rejection_reason  VARCHAR(500),
    verified_at       TIMESTAMP WITH TIME ZONE,
    verified_by       UUID,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_food_vendor_documents PRIMARY KEY (id),
    CONSTRAINT fk_food_vendor_documents_vendor FOREIGN KEY (vendor_id) REFERENCES food_vendors (id) ON DELETE CASCADE
);

CREATE INDEX idx_food_vendor_documents_vendor ON food_vendor_documents (vendor_id);

-- ------------------------------------------------------------
-- Grocery fulfilment centers / dark stores
-- ------------------------------------------------------------
CREATE TABLE fulfilment_centers (
    id                        UUID                     NOT NULL,
    user_id                   UUID                     NOT NULL,
    center_code               VARCHAR(12)              NOT NULL,
    center_name               VARCHAR(150)             NOT NULL,
    service_radius_km         NUMERIC(4, 1)            NOT NULL,
    storage_area_sq_ft        INTEGER                  NOT NULL,
    has_chilled_storage       BOOLEAN                  NOT NULL DEFAULT FALSE,
    has_frozen_storage        BOOLEAN                  NOT NULL DEFAULT FALSE,
    avg_dispatch_minutes      INTEGER                  NOT NULL,
    max_orders_per_hour       INTEGER,
    legal_name                VARCHAR(150)             NOT NULL,
    business_type             VARCHAR(30)              NOT NULL,
    gstin                     VARCHAR(15),
    pan                       VARCHAR(10)              NOT NULL,
    fssai_licence_number      VARCHAR(14)              NOT NULL,
    fssai_licence_expires_on  DATE                     NOT NULL,
    address_line1             VARCHAR(200)             NOT NULL,
    address_line2             VARCHAR(200),
    city                      VARCHAR(100)             NOT NULL,
    state                     VARCHAR(100)             NOT NULL,
    postal_code               VARCHAR(10)              NOT NULL,
    country_code              VARCHAR(2)               NOT NULL DEFAULT 'IN',
    latitude                  NUMERIC(9, 6)            NOT NULL,
    longitude                 NUMERIC(9, 6)            NOT NULL,
    opening_time              TIME,
    closing_time              TIME,
    bank_account_holder_name  VARCHAR(100),
    bank_account_number       VARCHAR(34),
    bank_ifsc                 VARCHAR(11),
    accepting_orders          BOOLEAN                  NOT NULL DEFAULT FALSE,
    verification_status       VARCHAR(30)              NOT NULL,
    verification_note         VARCHAR(500),
    verified_at               TIMESTAMP WITH TIME ZONE,
    verified_by               UUID,
    terms_accepted_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at                TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at                TIMESTAMP WITH TIME ZONE NOT NULL,
    version                   BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_fulfilment_centers PRIMARY KEY (id),
    CONSTRAINT uk_fulfilment_centers_user UNIQUE (user_id),
    CONSTRAINT uk_fulfilment_centers_code UNIQUE (center_code),
    CONSTRAINT uk_fulfilment_centers_fssai UNIQUE (fssai_licence_number),
    CONSTRAINT fk_fulfilment_centers_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_fulfilment_centers_status ON fulfilment_centers (verification_status);
CREATE INDEX idx_fulfilment_centers_city ON fulfilment_centers (city, accepting_orders);

CREATE TABLE fulfilment_center_documents (
    id                UUID                     NOT NULL,
    center_id         UUID                     NOT NULL,
    document_type     VARCHAR(40)              NOT NULL,
    document_number   VARCHAR(50),
    file_url          VARCHAR(1000)            NOT NULL,
    expires_on        DATE,
    status            VARCHAR(20)              NOT NULL,
    rejection_reason  VARCHAR(500),
    verified_at       TIMESTAMP WITH TIME ZONE,
    verified_by       UUID,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_fulfilment_center_documents PRIMARY KEY (id),
    CONSTRAINT fk_fulfilment_center_documents_center FOREIGN KEY (center_id) REFERENCES fulfilment_centers (id) ON DELETE CASCADE
);

CREATE INDEX idx_fulfilment_center_documents_center ON fulfilment_center_documents (center_id);

