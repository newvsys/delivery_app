-- ============================================================
-- Onboarding status: PENDING (awaiting admin review) -> ACTIVE (approved, can operate).
-- Renames PENDING_VERIFICATION -> PENDING and APPROVED -> ACTIVE; REJECTED / SUSPENDED are unchanged.
-- ============================================================

UPDATE delivery_partners  SET verification_status = 'PENDING' WHERE verification_status = 'PENDING_VERIFICATION';
UPDATE delivery_partners  SET verification_status = 'ACTIVE'  WHERE verification_status = 'APPROVED';

UPDATE delivery_persons   SET verification_status = 'PENDING' WHERE verification_status = 'PENDING_VERIFICATION';
UPDATE delivery_persons   SET verification_status = 'ACTIVE'  WHERE verification_status = 'APPROVED';

UPDATE delivery_vehicles  SET verification_status = 'PENDING' WHERE verification_status = 'PENDING_VERIFICATION';
UPDATE delivery_vehicles  SET verification_status = 'ACTIVE'  WHERE verification_status = 'APPROVED';

UPDATE food_vendors       SET verification_status = 'PENDING' WHERE verification_status = 'PENDING_VERIFICATION';
UPDATE food_vendors       SET verification_status = 'ACTIVE'  WHERE verification_status = 'APPROVED';

UPDATE fulfilment_centers SET verification_status = 'PENDING' WHERE verification_status = 'PENDING_VERIFICATION';
UPDATE fulfilment_centers SET verification_status = 'ACTIVE'  WHERE verification_status = 'APPROVED';

-- Accounts that are not active must not be open for orders
UPDATE food_vendors       SET accepting_orders = FALSE WHERE verification_status <> 'ACTIVE';
UPDATE fulfilment_centers SET accepting_orders = FALSE WHERE verification_status <> 'ACTIVE';

