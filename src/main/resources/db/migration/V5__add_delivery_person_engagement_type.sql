-- Direct (platform) riders vs riders working under a delivery partner.
ALTER TABLE delivery_persons
    ADD COLUMN engagement_type VARCHAR(20) NOT NULL DEFAULT 'PARTNER';

ALTER TABLE delivery_persons
    ADD CONSTRAINT ck_delivery_persons_engagement_type CHECK (engagement_type IN ('DIRECT', 'PARTNER'));

CREATE INDEX idx_delivery_persons_engagement_type ON delivery_persons (engagement_type, verification_status);

