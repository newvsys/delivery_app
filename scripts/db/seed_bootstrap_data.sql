-- ============================================================================================
-- Bootstrap / demo data: one ready-to-use account for EVERY role (com.delivery.user.model.Role)
-- with its profile rows, so web / Android / iOS apps can be tested end-to-end.
--
--   ADMIN              admin.seed@example.com          (+ support agent profile)
--   SUPPORT_AGENT      support.agent@example.com       (+ support agent profile)
--   CUSTOMER           customer.seed@example.com       (+ customer profile + default HOME address)
--   DELIVERY_PARTNER   delivery.partner@example.com    (+ fleet company, partner code DPSEED23, ACTIVE)
--   DELIVERY_PERSON    rider.partner@example.com       (+ rider under DPSEED23, motorcycle, ACTIVE)
--   DELIVERY_PERSON    rider.direct@example.com        (+ direct platform rider, scooter, ACTIVE)
--   RESTAURANT_OWNER   restaurant.owner@example.com    (legacy role - user only, no profile table)
--   FOOD_VENDOR        food.vendor@example.com         (+ restaurant outlet, ACTIVE, accepting orders)
--   FULFILMENT_CENTER  fulfilment.center@example.com   (+ grocery dark store FCSEED23, ACTIVE, accepting orders)
--
-- All accounts are ACTIVE with verified e-mail and phone; merchant / fleet profiles are pre-approved
-- (verification_status = ACTIVE) so no admin review is needed. Everything is located in Chennai
-- (T. Nagar) so stores, restaurant, riders and the customer address are within delivery radius.
--
-- Idempotent: rows are matched by e-mail / user and never duplicated or overwritten; safe to re-run.
-- Passwords are BCrypt ($2a$, cost 12) hashes produced by pgcrypto - compatible with BCryptPasswordEncoder.
--
-- Run (see scripts/db/seed-bootstrap-data.ps1):
--   docker exec -i delivery-api-db psql -U postgres -d delivery -v ON_ERROR_STOP=1 \
--       -v seed_password='YourPassword' < scripts/db/seed_bootstrap_data.sql
-- DEV / TEST ONLY - do not load into production (shared, well-known password).
-- ============================================================================================

\if :{?seed_password}
\else
\set seed_password 'Seed@Delivery2026'
\endif

SET client_min_messages = warning;
CREATE EXTENSION IF NOT EXISTS pgcrypto;

BEGIN;

CREATE TEMP TABLE seed_users (
    email      VARCHAR(254),
    phone      VARCHAR(20),
    full_name  VARCHAR(100),
    role       VARCHAR(30)
) ON COMMIT DROP;

INSERT INTO seed_users (email, phone, full_name, role) VALUES
    ('admin.seed@example.com',        '+919000000001', 'Seed Administrator',     'ADMIN'),
    ('support.agent@example.com',     '+919000000002', 'Seed Support Agent',     'SUPPORT_AGENT'),
    ('customer.seed@example.com',     '+919000000003', 'Seed Customer',          'CUSTOMER'),
    ('delivery.partner@example.com',  '+919000000004', 'Seed Fleet Owner',       'DELIVERY_PARTNER'),
    ('rider.partner@example.com',     '+919000000005', 'Seed Partner Rider',     'DELIVERY_PERSON'),
    ('rider.direct@example.com',      '+919000000006', 'Seed Direct Rider',      'DELIVERY_PERSON'),
    ('restaurant.owner@example.com',  '+919000000007', 'Seed Restaurant Owner',  'RESTAURANT_OWNER'),
    ('food.vendor@example.com',       '+919000000008', 'Seed Food Vendor',       'FOOD_VENDOR'),
    ('fulfilment.center@example.com', '+919000000009', 'Seed Fulfilment Center', 'FULFILMENT_CENTER');

-- ------------------------------------------------------------
-- Users (skipped when the e-mail or phone is already registered)
-- ------------------------------------------------------------
INSERT INTO users (id, email, phone, password_hash, full_name, role, status, email_verified, phone_verified,
                   failed_login_attempts, created_at, updated_at, version)
SELECT gen_random_uuid(), s.email, s.phone, crypt(:'seed_password', gen_salt('bf', 12)), s.full_name, s.role,
       'ACTIVE', TRUE, TRUE, 0, now(), now(), 0
FROM seed_users s
WHERE NOT EXISTS (SELECT 1 FROM users u WHERE u.email = s.email OR u.phone = s.phone);

-- ------------------------------------------------------------
-- Support agent profiles (ADMIN + SUPPORT_AGENT)
-- ------------------------------------------------------------
INSERT INTO support_agents (user_id, display_name, availability, max_concurrent_chats, created_at, updated_at, version)
SELECT u.id, CASE u.role WHEN 'ADMIN' THEN 'Admin' ELSE 'Priya (Support)' END, 'OFFLINE', 5, now(), now(), 0
FROM users u
WHERE u.email IN ('admin.seed@example.com', 'support.agent@example.com')
ON CONFLICT (user_id) DO NOTHING;

-- ------------------------------------------------------------
-- Customer profile + default address
-- ------------------------------------------------------------
INSERT INTO customers (id, user_id, date_of_birth, gender, preferred_language, marketing_opt_in, terms_accepted_at,
                       created_at, updated_at, version)
SELECT gen_random_uuid(), u.id, DATE '1995-06-15', 'FEMALE', 'en', FALSE, now(), now(), now(), 0
FROM users u WHERE u.email = 'customer.seed@example.com'
ON CONFLICT (user_id) DO NOTHING;

INSERT INTO customer_addresses (id, customer_id, label, address_line1, address_line2, landmark, city, state,
                                postal_code, country_code, latitude, longitude, is_default, created_at, updated_at)
SELECT gen_random_uuid(), c.id, 'HOME', '12, Usman Road', 'Flat 3B', 'Near Panagal Park', 'Chennai', 'Tamil Nadu',
       '600017', 'IN', 13.041800, 80.234100, TRUE, now(), now()
FROM customers c JOIN users u ON u.id = c.user_id
WHERE u.email = 'customer.seed@example.com'
  AND NOT EXISTS (SELECT 1 FROM customer_addresses a WHERE a.customer_id = c.id);

-- ------------------------------------------------------------
-- Delivery partner (fleet company)
-- ------------------------------------------------------------
INSERT INTO delivery_partners (id, user_id, partner_code, business_name, business_type, gstin, pan,
                               address_line1, address_line2, city, state, postal_code, country_code,
                               bank_account_holder_name, bank_account_number, bank_ifsc,
                               verification_status, verification_note, verified_at, verified_by,
                               terms_accepted_at, created_at, updated_at, version)
SELECT gen_random_uuid(), u.id, 'DPSEED23', 'Seed Fleet Logistics', 'PRIVATE_LIMITED', '33AAACS1234F1Z5', 'AAACS1234F',
       '45, GN Chetty Road', NULL, 'Chennai', 'Tamil Nadu', '600017', 'IN',
       'Seed Fleet Logistics Pvt Ltd', '50100012345671', 'HDFC0000123',
       'ACTIVE', 'Seed data - pre-approved', now(), (SELECT id FROM users WHERE email = 'admin.seed@example.com'),
       now(), now(), now(), 0
FROM users u WHERE u.email = 'delivery.partner@example.com'
ON CONFLICT DO NOTHING;

-- ------------------------------------------------------------
-- Delivery persons (riders): one under the partner, one direct
-- ------------------------------------------------------------
INSERT INTO delivery_persons (id, user_id, date_of_birth, gender, address_line1, address_line2, city, state,
                              postal_code, country_code, emergency_contact_name, emergency_contact_phone,
                              bank_account_holder_name, bank_account_number, bank_ifsc,
                              verification_status, verification_note, verified_at, verified_by,
                              availability_status, current_latitude, current_longitude, last_location_at,
                              total_deliveries, engagement_type, terms_accepted_at, created_at, updated_at, version)
SELECT gen_random_uuid(), u.id, r.dob, 'MALE', r.addr, NULL, 'Chennai', 'Tamil Nadu', '600017', 'IN',
       'Emergency Contact', '+919000000099', u.full_name, r.account, 'SBIN0001234',
       'ACTIVE', 'Seed data - pre-approved', now(), (SELECT id FROM users WHERE email = 'admin.seed@example.com'),
       'OFFLINE', r.lat, r.lng, now(), 0, r.engagement, now(), now(), now(), 0
FROM users u
JOIN (VALUES
        ('rider.partner@example.com', DATE '1998-03-10', '7, Pondy Bazaar',   '30100012345672', 13.042500, 80.233800, 'PARTNER'),
        ('rider.direct@example.com',  DATE '1997-11-21', '22, Thyagaraya Rd', '30100012345673', 13.039900, 80.236200, 'DIRECT')
     ) AS r(email, dob, addr, account, lat, lng, engagement) ON r.email = u.email
ON CONFLICT (user_id) DO NOTHING;

INSERT INTO delivery_vehicles (id, person_id, vehicle_type, registration_number, make, model, color,
                               insurance_expires_on, is_active, verification_status, created_at, updated_at)
SELECT gen_random_uuid(), p.id, v.vtype, v.reg, v.make, v.model, v.color, DATE '2027-12-31', TRUE, 'ACTIVE', now(), now()
FROM delivery_persons p JOIN users u ON u.id = p.user_id
JOIN (VALUES
        ('rider.partner@example.com', 'MOTORCYCLE', 'TN09SD2301', 'Hero',  'Splendor+', 'Black'),
        ('rider.direct@example.com',  'SCOOTER',    'TN09SD2302', 'Honda', 'Activa 6G', 'Grey')
     ) AS v(email, vtype, reg, make, model, color) ON v.email = u.email
WHERE NOT EXISTS (SELECT 1 FROM delivery_vehicles x WHERE x.person_id = p.id)
ON CONFLICT DO NOTHING;

INSERT INTO delivery_partner_person_mapping (id, partner_id, person_id, status, joined_at, created_at, updated_at, version)
SELECT gen_random_uuid(), dp.id, p.id, 'ACTIVE', now(), now(), now(), 0
FROM delivery_partners dp, delivery_persons p JOIN users u ON u.id = p.user_id
WHERE dp.partner_code = 'DPSEED23' AND u.email = 'rider.partner@example.com'
ON CONFLICT (partner_id, person_id) DO NOTHING;

-- ------------------------------------------------------------
-- Food vendor (restaurant outlet)
-- ------------------------------------------------------------
INSERT INTO food_vendors (id, user_id, outlet_name, vendor_type, food_preference, cuisines, avg_preparation_minutes,
                          min_order_amount, packaging_charge, legal_name, business_type, gstin, pan,
                          fssai_licence_number, fssai_licence_expires_on, address_line1, address_line2, city, state,
                          postal_code, country_code, latitude, longitude, opening_time, closing_time,
                          bank_account_holder_name, bank_account_number, bank_ifsc, accepting_orders,
                          verification_status, verification_note, verified_at, verified_by,
                          terms_accepted_at, created_at, updated_at, version)
SELECT gen_random_uuid(), u.id, 'Seed Spice Kitchen', 'RESTAURANT', 'VEG_AND_NON_VEG', 'South Indian,Chettinad,Biryani', 25,
       100.00, 10.00, 'Seed Spice Kitchen LLP', 'LLP', '33AAKFS5678K1Z2', 'AAKFS5678K',
       '12423999000123', DATE '2028-03-31', '88, Sir Theyagaraya Road', NULL, 'Chennai', 'Tamil Nadu',
       '600017', 'IN', 13.040500, 80.233700, TIME '09:00', TIME '23:00',
       'Seed Spice Kitchen LLP', '50200012345674', 'ICIC0000456', TRUE,
       'ACTIVE', 'Seed data - pre-approved', now(), (SELECT id FROM users WHERE email = 'admin.seed@example.com'),
       now(), now(), now(), 0
FROM users u WHERE u.email = 'food.vendor@example.com'
ON CONFLICT DO NOTHING;

-- ------------------------------------------------------------
-- Fulfilment center (grocery dark store)
-- ------------------------------------------------------------
INSERT INTO fulfilment_centers (id, user_id, center_code, center_name, service_radius_km, storage_area_sq_ft,
                                has_chilled_storage, has_frozen_storage, avg_dispatch_minutes, max_orders_per_hour,
                                legal_name, business_type, gstin, pan, fssai_licence_number, fssai_licence_expires_on,
                                address_line1, address_line2, city, state, postal_code, country_code, latitude, longitude,
                                opening_time, closing_time, bank_account_holder_name, bank_account_number, bank_ifsc,
                                accepting_orders, verification_status, verification_note, verified_at, verified_by,
                                terms_accepted_at, created_at, updated_at, version)
SELECT gen_random_uuid(), u.id, 'FCSEED23', 'Seed Dark Store T. Nagar', 5.0, 3500,
       TRUE, TRUE, 10, 120,
       'Seed Quick Commerce Pvt Ltd', 'PRIVATE_LIMITED', '33AABCS9012M1Z8', 'AABCS9012M', '12423999000456', DATE '2028-03-31',
       '5, Burkit Road', NULL, 'Chennai', 'Tamil Nadu', '600017', 'IN', 13.045000, 80.237500,
       TIME '06:00', TIME '23:59', 'Seed Quick Commerce Pvt Ltd', '50200012345675', 'UTIB0000789',
       TRUE, 'ACTIVE', 'Seed data - pre-approved', now(), (SELECT id FROM users WHERE email = 'admin.seed@example.com'),
       now(), now(), now(), 0
FROM users u WHERE u.email = 'fulfilment.center@example.com'
ON CONFLICT DO NOTHING;

COMMIT;

-- Summary of the seeded accounts
SELECT u.role, u.email, u.phone, u.status,
       COALESCE(dp.verification_status, p.verification_status, fv.verification_status, fc.verification_status,
                CASE WHEN c.id IS NOT NULL OR sa.user_id IS NOT NULL THEN 'n/a' END) AS onboarding,
       COALESCE(dp.partner_code, fc.center_code, p.engagement_type) AS info
FROM users u
LEFT JOIN customers c           ON c.user_id = u.id
LEFT JOIN delivery_partners dp  ON dp.user_id = u.id
LEFT JOIN delivery_persons p    ON p.user_id = u.id
LEFT JOIN food_vendors fv       ON fv.user_id = u.id
LEFT JOIN fulfilment_centers fc ON fc.user_id = u.id
LEFT JOIN support_agents sa     ON sa.user_id = u.id
WHERE u.email IN (SELECT email FROM (VALUES
        ('admin.seed@example.com'), ('support.agent@example.com'), ('customer.seed@example.com'),
        ('delivery.partner@example.com'), ('rider.partner@example.com'), ('rider.direct@example.com'),
        ('restaurant.owner@example.com'), ('food.vendor@example.com'), ('fulfilment.center@example.com')) AS e(email))
ORDER BY u.role, u.email;


