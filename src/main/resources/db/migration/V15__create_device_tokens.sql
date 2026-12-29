-- ============================================================
-- Firebase Cloud Messaging (FCM) device tokens: every signed-in app / browser registers its token so the backend
-- can push order updates to customers, delivery persons, stores / restaurants and admins.
-- ============================================================

CREATE TABLE device_tokens (
    id            UUID                     NOT NULL,
    user_id       UUID                     NOT NULL,
    token         VARCHAR(512)             NOT NULL,
    -- WEB / ANDROID / IOS
    platform      VARCHAR(20)              NOT NULL,
    active        BOOLEAN                  NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_device_tokens PRIMARY KEY (id),
    CONSTRAINT uk_device_tokens_token UNIQUE (token),
    CONSTRAINT fk_device_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_device_tokens_user ON device_tokens (user_id, active);

