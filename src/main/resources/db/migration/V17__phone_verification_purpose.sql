-- ============================================================
-- OTPs are now also used for "login with OTP" and "forgot password". The purpose is stored so an OTP
-- verified for one purpose (e.g. registration) can never be used for another (e.g. login).
-- ============================================================
ALTER TABLE phone_verifications
    ADD COLUMN purpose VARCHAR(20) NOT NULL DEFAULT 'REGISTRATION';

ALTER TABLE phone_verifications
    ADD CONSTRAINT ck_phone_verifications_purpose CHECK (purpose IN ('REGISTRATION', 'LOGIN', 'PASSWORD_RESET'));

