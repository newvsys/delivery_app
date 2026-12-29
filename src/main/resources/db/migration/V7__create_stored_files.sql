-- ============================================================
-- File storage (Cloudinary): uploaded images and registration documents.
-- Documents now reference a stored file instead of an arbitrary external URL; file_url is kept for
-- existing rows and as the permanent (for private files: signature-protected) Cloudinary URL.
-- ============================================================

CREATE TABLE stored_files (
    id                     UUID                     NOT NULL,
    purpose                VARCHAR(30)              NOT NULL,
    status                 VARCHAR(20)              NOT NULL,
    provider               VARCHAR(20)              NOT NULL,
    public_id              VARCHAR(255)             NOT NULL,
    resource_type          VARCHAR(10)              NOT NULL,
    delivery_type          VARCHAR(20)              NOT NULL,
    format                 VARCHAR(10),
    secure_url             VARCHAR(1000)            NOT NULL,
    content_type           VARCHAR(50)              NOT NULL,
    size_bytes             BIGINT                   NOT NULL,
    original_filename      VARCHAR(255),
    owner_user_id          UUID,
    phone_verification_id  UUID,
    attached_at            TIMESTAMP WITH TIME ZONE,
    created_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    version                BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT pk_stored_files PRIMARY KEY (id),
    CONSTRAINT uk_stored_files_public_id UNIQUE (provider, resource_type, delivery_type, public_id),
    CONSTRAINT fk_stored_files_owner FOREIGN KEY (owner_user_id) REFERENCES users (id) ON DELETE SET NULL
);

CREATE INDEX idx_stored_files_status_created ON stored_files (status, created_at);
CREATE INDEX idx_stored_files_owner ON stored_files (owner_user_id, status);
CREATE INDEX idx_stored_files_verification ON stored_files (phone_verification_id);

-- ------------------------------------------------------------
-- Documents -> stored file
-- ------------------------------------------------------------
ALTER TABLE delivery_partner_documents ADD COLUMN file_id UUID;
ALTER TABLE delivery_partner_documents
    ADD CONSTRAINT fk_delivery_partner_documents_file FOREIGN KEY (file_id) REFERENCES stored_files (id);

ALTER TABLE delivery_person_documents ADD COLUMN file_id UUID;
ALTER TABLE delivery_person_documents
    ADD CONSTRAINT fk_delivery_person_documents_file FOREIGN KEY (file_id) REFERENCES stored_files (id);

ALTER TABLE food_vendor_documents ADD COLUMN file_id UUID;
ALTER TABLE food_vendor_documents
    ADD CONSTRAINT fk_food_vendor_documents_file FOREIGN KEY (file_id) REFERENCES stored_files (id);

ALTER TABLE fulfilment_center_documents ADD COLUMN file_id UUID;
ALTER TABLE fulfilment_center_documents
    ADD CONSTRAINT fk_fulfilment_center_documents_file FOREIGN KEY (file_id) REFERENCES stored_files (id);

-- ------------------------------------------------------------
-- Images
-- ------------------------------------------------------------
ALTER TABLE delivery_persons ADD COLUMN profile_photo_file_id UUID;
ALTER TABLE delivery_persons
    ADD CONSTRAINT fk_delivery_persons_profile_photo FOREIGN KEY (profile_photo_file_id) REFERENCES stored_files (id);

ALTER TABLE food_vendors ADD COLUMN logo_file_id UUID;
ALTER TABLE food_vendors ADD COLUMN cover_image_file_id UUID;
ALTER TABLE food_vendors
    ADD CONSTRAINT fk_food_vendors_logo FOREIGN KEY (logo_file_id) REFERENCES stored_files (id);
ALTER TABLE food_vendors
    ADD CONSTRAINT fk_food_vendors_cover_image FOREIGN KEY (cover_image_file_id) REFERENCES stored_files (id);

ALTER TABLE fulfilment_centers ADD COLUMN image_file_id UUID;
ALTER TABLE fulfilment_centers
    ADD CONSTRAINT fk_fulfilment_centers_image FOREIGN KEY (image_file_id) REFERENCES stored_files (id);

