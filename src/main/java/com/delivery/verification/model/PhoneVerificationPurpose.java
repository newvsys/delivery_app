package com.delivery.verification.model;

/** What a phone OTP may be used for. An OTP is only accepted by the flow it was requested for. */
public enum PhoneVerificationPurpose {
    /** Verify a new mobile number before registration (number must NOT be registered yet). */
    REGISTRATION,
    /** Sign in with an OTP instead of the password (number must belong to an account). */
    LOGIN,
    /** Forgot password: set a new password after proving ownership of the account's number. */
    PASSWORD_RESET
}

