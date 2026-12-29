-- ------------------------------------------------------------
-- Customer profile (1:1 with users having role CUSTOMER).
-- Credentials and identity (email/phone/name) stay in "users".
-- ------------------------------------------------------------
CREATE TABLE customers (
    id                  UUID                     NOT NULL,
    user_id             UUID                     NOT NULL,
    date_of_birth       DATE,
    gender              VARCHAR(20),
    preferred_language  VARCHAR(10)              NOT NULL DEFAULT 'en',
    marketing_opt_in    BOOLEAN                  NOT NULL DEFAULT FALSE,
    terms_accepted_at   TIMESTAMP WITH TIME ZONE,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    version             BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_customers PRIMARY KEY (id),
    CONSTRAINT uk_customers_user UNIQUE (user_id),
    CONSTRAINT fk_customers_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

-- ------------------------------------------------------------
-- Customer delivery addresses
-- ------------------------------------------------------------
CREATE TABLE customer_addresses (
    id              UUID                     NOT NULL,
    customer_id     UUID                     NOT NULL,
    label           VARCHAR(20)              NOT NULL,
    address_line1   VARCHAR(200)             NOT NULL,
    address_line2   VARCHAR(200),
    landmark        VARCHAR(100),
    city            VARCHAR(100)             NOT NULL,
    state           VARCHAR(100)             NOT NULL,
    postal_code     VARCHAR(10)              NOT NULL,
    country_code    VARCHAR(2)               NOT NULL DEFAULT 'IN',
    latitude        NUMERIC(9, 6),
    longitude       NUMERIC(9, 6),
    is_default      BOOLEAN                  NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_customer_addresses PRIMARY KEY (id),
    CONSTRAINT fk_customer_addresses_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE CASCADE,
    CONSTRAINT ck_customer_addresses_coordinates CHECK ((latitude IS NULL) = (longitude IS NULL))
);

CREATE INDEX idx_customer_addresses_customer ON customer_addresses (customer_id);

