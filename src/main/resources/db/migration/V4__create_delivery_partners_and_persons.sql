-- ============================================================
-- Delivery partners (companies / fleet owners) and delivery persons (riders).
-- Authentication for both lives in "users" (roles DELIVERY_PARTNER / DELIVERY_PERSON).
-- Document numbers of identity documents are stored masked where required (e.g. Aadhaar: last 4 digits).
-- ============================================================

-- ------------------------------------------------------------
-- Partner / company information (1:1 with a DELIVERY_PARTNER user)
-- ------------------------------------------------------------
CREATE TABLE delivery_partners (
    id                        UUID                     NOT NULL,
    user_id                   UUID                     NOT NULL,
    partner_code              VARCHAR(12)              NOT NULL,
    business_name             VARCHAR(150)             NOT NULL,
    business_type             VARCHAR(30)              NOT NULL,
    gstin                     VARCHAR(15),
    pan                       VARCHAR(10),
    address_line1             VARCHAR(200)             NOT NULL,
    address_line2             VARCHAR(200),
    city                      VARCHAR(100)             NOT NULL,
    state                     VARCHAR(100)             NOT NULL,
    postal_code               VARCHAR(10)              NOT NULL,
    country_code              VARCHAR(2)               NOT NULL DEFAULT 'IN',
    bank_account_holder_name  VARCHAR(100),
    bank_account_number       VARCHAR(34),
    bank_ifsc                 VARCHAR(11),
    verification_status       VARCHAR(30)              NOT NULL,
    verification_note         VARCHAR(500),
    verified_at               TIMESTAMP WITH TIME ZONE,
    verified_by               UUID,
    terms_accepted_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at                TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at                TIMESTAMP WITH TIME ZONE NOT NULL,
    version                   BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_delivery_partners PRIMARY KEY (id),
    CONSTRAINT uk_delivery_partners_user UNIQUE (user_id),
    CONSTRAINT uk_delivery_partners_code UNIQUE (partner_code),
    CONSTRAINT uk_delivery_partners_gstin UNIQUE (gstin),
    CONSTRAINT fk_delivery_partners_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_delivery_partners_status ON delivery_partners (verification_status);

-- ------------------------------------------------------------
-- Partner business documents (GST certificate, PAN, registration, cancelled cheque, ...)
-- ------------------------------------------------------------
CREATE TABLE delivery_partner_documents (
    id                UUID                     NOT NULL,
    partner_id        UUID                     NOT NULL,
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
    CONSTRAINT pk_delivery_partner_documents PRIMARY KEY (id),
    CONSTRAINT fk_delivery_partner_documents_partner FOREIGN KEY (partner_id) REFERENCES delivery_partners (id) ON DELETE CASCADE
);

CREATE INDEX idx_delivery_partner_documents_partner ON delivery_partner_documents (partner_id);

-- ------------------------------------------------------------
-- Individual rider information (1:1 with a DELIVERY_PERSON user)
-- ------------------------------------------------------------
CREATE TABLE delivery_persons (
    id                        UUID                     NOT NULL,
    user_id                   UUID                     NOT NULL,
    date_of_birth             DATE                     NOT NULL,
    gender                    VARCHAR(20),
    address_line1             VARCHAR(200)             NOT NULL,
    address_line2             VARCHAR(200),
    city                      VARCHAR(100)             NOT NULL,
    state                     VARCHAR(100)             NOT NULL,
    postal_code               VARCHAR(10)              NOT NULL,
    country_code              VARCHAR(2)               NOT NULL DEFAULT 'IN',
    emergency_contact_name    VARCHAR(100),
    emergency_contact_phone   VARCHAR(20),
    bank_account_holder_name  VARCHAR(100),
    bank_account_number       VARCHAR(34),
    bank_ifsc                 VARCHAR(11),
    verification_status       VARCHAR(30)              NOT NULL,
    verification_note         VARCHAR(500),
    verified_at               TIMESTAMP WITH TIME ZONE,
    verified_by               UUID,
    availability_status       VARCHAR(20)              NOT NULL DEFAULT 'OFFLINE',
    current_latitude          NUMERIC(9, 6),
    current_longitude         NUMERIC(9, 6),
    last_location_at          TIMESTAMP WITH TIME ZONE,
    rating                    NUMERIC(3, 2),
    total_deliveries          INTEGER                  NOT NULL DEFAULT 0,
    terms_accepted_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at                TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at                TIMESTAMP WITH TIME ZONE NOT NULL,
    version                   BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_delivery_persons PRIMARY KEY (id),
    CONSTRAINT uk_delivery_persons_user UNIQUE (user_id),
    CONSTRAINT fk_delivery_persons_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_delivery_persons_status ON delivery_persons (verification_status);
CREATE INDEX idx_delivery_persons_city_availability ON delivery_persons (city, availability_status);

-- ------------------------------------------------------------
-- Rider identity and licence documents
-- ------------------------------------------------------------
CREATE TABLE delivery_person_documents (
    id                UUID                     NOT NULL,
    person_id         UUID                     NOT NULL,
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
    CONSTRAINT pk_delivery_person_documents PRIMARY KEY (id),
    CONSTRAINT fk_delivery_person_documents_person FOREIGN KEY (person_id) REFERENCES delivery_persons (id) ON DELETE CASCADE
);

CREATE INDEX idx_delivery_person_documents_person ON delivery_person_documents (person_id);

-- ------------------------------------------------------------
-- Vehicles used by riders
-- ------------------------------------------------------------
CREATE TABLE delivery_vehicles (
    id                    UUID                     NOT NULL,
    person_id             UUID                     NOT NULL,
    vehicle_type          VARCHAR(20)              NOT NULL,
    registration_number   VARCHAR(20),
    make                  VARCHAR(50),
    model                 VARCHAR(50),
    color                 VARCHAR(30),
    insurance_expires_on  DATE,
    is_active             BOOLEAN                  NOT NULL DEFAULT TRUE,
    verification_status   VARCHAR(30)              NOT NULL,
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_delivery_vehicles PRIMARY KEY (id),
    CONSTRAINT uk_delivery_vehicles_registration UNIQUE (registration_number),
    CONSTRAINT fk_delivery_vehicles_person FOREIGN KEY (person_id) REFERENCES delivery_persons (id) ON DELETE CASCADE
);

CREATE INDEX idx_delivery_vehicles_person ON delivery_vehicles (person_id);

-- ------------------------------------------------------------
-- Partner-to-person relationship (a rider is ACTIVE with at most one partner at a time)
-- ------------------------------------------------------------
CREATE TABLE delivery_partner_person_mapping (
    id           UUID                     NOT NULL,
    partner_id   UUID                     NOT NULL,
    person_id    UUID                     NOT NULL,
    status       VARCHAR(20)              NOT NULL,
    joined_at    TIMESTAMP WITH TIME ZONE,
    ended_at     TIMESTAMP WITH TIME ZONE,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    version      BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_delivery_partner_person_mapping PRIMARY KEY (id),
    CONSTRAINT uk_delivery_partner_person_mapping UNIQUE (partner_id, person_id),
    CONSTRAINT fk_dppm_partner FOREIGN KEY (partner_id) REFERENCES delivery_partners (id) ON DELETE CASCADE,
    CONSTRAINT fk_dppm_person FOREIGN KEY (person_id) REFERENCES delivery_persons (id) ON DELETE CASCADE
);

CREATE INDEX idx_dppm_person_status ON delivery_partner_person_mapping (person_id, status);

-- ------------------------------------------------------------
-- Order delivery assignments (order_id gets its FK once the orders table exists)
-- ------------------------------------------------------------
CREATE TABLE delivery_assignments (
    id                    UUID                     NOT NULL,
    order_id              UUID                     NOT NULL,
    person_id             UUID                     NOT NULL,
    partner_id            UUID,
    vehicle_id            UUID,
    status                VARCHAR(20)              NOT NULL,
    pickup_latitude       NUMERIC(9, 6),
    pickup_longitude      NUMERIC(9, 6),
    drop_latitude         NUMERIC(9, 6),
    drop_longitude        NUMERIC(9, 6),
    distance_km           NUMERIC(8, 2),
    delivery_fee          NUMERIC(10, 2),
    assigned_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    accepted_at           TIMESTAMP WITH TIME ZONE,
    picked_up_at          TIMESTAMP WITH TIME ZONE,
    delivered_at          TIMESTAMP WITH TIME ZONE,
    cancelled_at          TIMESTAMP WITH TIME ZONE,
    cancellation_reason   VARCHAR(500),
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    version               BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_delivery_assignments PRIMARY KEY (id),
    CONSTRAINT fk_delivery_assignments_person FOREIGN KEY (person_id) REFERENCES delivery_persons (id),
    CONSTRAINT fk_delivery_assignments_partner FOREIGN KEY (partner_id) REFERENCES delivery_partners (id),
    CONSTRAINT fk_delivery_assignments_vehicle FOREIGN KEY (vehicle_id) REFERENCES delivery_vehicles (id)
);

CREATE INDEX idx_delivery_assignments_order ON delivery_assignments (order_id);
CREATE INDEX idx_delivery_assignments_person_status ON delivery_assignments (person_id, status);
CREATE INDEX idx_delivery_assignments_partner ON delivery_assignments (partner_id);

-- ------------------------------------------------------------
-- Partner payments (periodic settlements)
-- ------------------------------------------------------------
CREATE TABLE delivery_partner_settlements (
    id                  UUID                     NOT NULL,
    partner_id          UUID                     NOT NULL,
    period_start        DATE                     NOT NULL,
    period_end          DATE                     NOT NULL,
    total_deliveries    INTEGER                  NOT NULL DEFAULT 0,
    gross_amount        NUMERIC(12, 2)           NOT NULL DEFAULT 0,
    commission_amount   NUMERIC(12, 2)           NOT NULL DEFAULT 0,
    adjustment_amount   NUMERIC(12, 2)           NOT NULL DEFAULT 0,
    net_amount          NUMERIC(12, 2)           NOT NULL DEFAULT 0,
    currency            VARCHAR(3)               NOT NULL DEFAULT 'INR',
    status              VARCHAR(20)              NOT NULL,
    payment_reference   VARCHAR(100),
    paid_at             TIMESTAMP WITH TIME ZONE,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    version             BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_delivery_partner_settlements PRIMARY KEY (id),
    CONSTRAINT uk_delivery_partner_settlements_period UNIQUE (partner_id, period_start, period_end),
    CONSTRAINT fk_delivery_partner_settlements_partner FOREIGN KEY (partner_id) REFERENCES delivery_partners (id),
    CONSTRAINT ck_delivery_partner_settlements_period CHECK (period_end >= period_start)
);

-- ------------------------------------------------------------
-- Rider earnings (per delivery, incentives, tips, penalties, ...)
-- ------------------------------------------------------------
CREATE TABLE delivery_person_earnings (
    id               UUID                     NOT NULL,
    person_id        UUID                     NOT NULL,
    partner_id       UUID,
    assignment_id    UUID,
    settlement_id    UUID,
    earning_type     VARCHAR(20)              NOT NULL,
    amount           NUMERIC(10, 2)           NOT NULL,
    currency         VARCHAR(3)               NOT NULL DEFAULT 'INR',
    status           VARCHAR(20)              NOT NULL,
    description      VARCHAR(255),
    earned_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    settled_at       TIMESTAMP WITH TIME ZONE,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_delivery_person_earnings PRIMARY KEY (id),
    CONSTRAINT fk_delivery_person_earnings_person FOREIGN KEY (person_id) REFERENCES delivery_persons (id),
    CONSTRAINT fk_delivery_person_earnings_partner FOREIGN KEY (partner_id) REFERENCES delivery_partners (id),
    CONSTRAINT fk_delivery_person_earnings_assignment FOREIGN KEY (assignment_id) REFERENCES delivery_assignments (id),
    CONSTRAINT fk_delivery_person_earnings_settlement FOREIGN KEY (settlement_id) REFERENCES delivery_partner_settlements (id)
);

CREATE INDEX idx_delivery_person_earnings_person_earned ON delivery_person_earnings (person_id, earned_at);
CREATE INDEX idx_delivery_person_earnings_settlement ON delivery_person_earnings (settlement_id);

