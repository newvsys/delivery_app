-- ============================================================
-- Store the Cloudinary URL of images directly on the owning row (alongside the stored file reference),
-- like file_url on the document tables, for easy reference / reporting.
-- ============================================================

ALTER TABLE delivery_persons ADD COLUMN profile_photo_url VARCHAR(1000);
ALTER TABLE food_vendors ADD COLUMN logo_url VARCHAR(1000);
ALTER TABLE food_vendors ADD COLUMN cover_image_url VARCHAR(1000);
ALTER TABLE fulfilment_centers ADD COLUMN image_url VARCHAR(1000);

-- Backfill rows that already reference an uploaded image
UPDATE delivery_persons p SET profile_photo_url = f.secure_url
FROM stored_files f WHERE p.profile_photo_file_id = f.id;

UPDATE food_vendors v SET logo_url = f.secure_url
FROM stored_files f WHERE v.logo_file_id = f.id;

UPDATE food_vendors v SET cover_image_url = f.secure_url
FROM stored_files f WHERE v.cover_image_file_id = f.id;

UPDATE fulfilment_centers c SET image_url = f.secure_url
FROM stored_files f WHERE c.image_file_id = f.id;

-- Documents: make sure file_url holds the Cloudinary URL for every document linked to an upload
UPDATE delivery_partner_documents d SET file_url = f.secure_url
FROM stored_files f WHERE d.file_id = f.id AND d.file_url <> f.secure_url;

UPDATE delivery_person_documents d SET file_url = f.secure_url
FROM stored_files f WHERE d.file_id = f.id AND d.file_url <> f.secure_url;

UPDATE food_vendor_documents d SET file_url = f.secure_url
FROM stored_files f WHERE d.file_id = f.id AND d.file_url <> f.secure_url;

UPDATE fulfilment_center_documents d SET file_url = f.secure_url
FROM stored_files f WHERE d.file_id = f.id AND d.file_url <> f.secure_url;

