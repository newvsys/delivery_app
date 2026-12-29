-- ------------------------------------------------------------
-- Users
-- ------------------------------------------------------------
CREATE TABLE users (
    id                     UUID                     NOT NULL,
    email                  VARCHAR(254)             NOT NULL,
    phone                  VARCHAR(20),
    password_hash          VARCHAR(100)             NOT NULL,
    full_name              VARCHAR(100)             NOT NULL,
    role                   VARCHAR(30)              NOT NULL,
    status                 VARCHAR(20)              NOT NULL,
    email_verified         BOOLEAN                  NOT NULL DEFAULT FALSE,
    phone_verified         BOOLEAN                  NOT NULL DEFAULT FALSE,
    failed_login_attempts  INTEGER                  NOT NULL DEFAULT 0,
    locked_until           TIMESTAMP WITH TIME ZONE,
    last_login_at          TIMESTAMP WITH TIME ZONE,
    created_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    version                BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT uk_users_phone UNIQUE (phone)
);

CREATE INDEX idx_users_role ON users (role);

-- ------------------------------------------------------------
-- Refresh tokens (only SHA-256 hashes are stored, never raw tokens)
-- ------------------------------------------------------------
CREATE TABLE refresh_tokens (
    id             UUID                     NOT NULL,
    user_id        UUID                     NOT NULL,
    token_hash     VARCHAR(64)              NOT NULL,
    family_id      UUID                     NOT NULL,
    client_type    VARCHAR(20)              NOT NULL,
    device_name    VARCHAR(255),
    ip_address     VARCHAR(45),
    expires_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at     TIMESTAMP WITH TIME ZONE,
    revoke_reason  VARCHAR(30),
    CONSTRAINT pk_refresh_tokens PRIMARY KEY (id),
    CONSTRAINT uk_refresh_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);
CREATE INDEX idx_refresh_tokens_expires ON refresh_tokens (expires_at);

