-- ------------------------------------------------------------
-- OTP based phone number verification (MSG91) done before customer registration.
-- A row is single use: PENDING -> VERIFIED -> CONSUMED (by registration).
-- ------------------------------------------------------------
CREATE TABLE phone_verifications (
    id               UUID                     NOT NULL,
    phone            VARCHAR(20)              NOT NULL,
    provider_req_id  VARCHAR(100)             NOT NULL,
    status           VARCHAR(20)              NOT NULL,
    verify_attempts  INT                      NOT NULL DEFAULT 0,
    resend_count     INT                      NOT NULL DEFAULT 0,
    expires_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    verified_at      TIMESTAMP WITH TIME ZONE,
    consumed_at      TIMESTAMP WITH TIME ZONE,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    version          BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_phone_verifications PRIMARY KEY (id)
);

CREATE INDEX idx_phone_verifications_phone_created ON phone_verifications (phone, created_at);

