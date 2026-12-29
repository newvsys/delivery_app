package com.delivery.verification.model;

public enum PhoneVerificationStatus {
    /** OTP sent, waiting for the user to enter it. */
    PENDING,
    /** OTP verified; can be used once for registration until it expires. */
    VERIFIED,
    /** Used by a successful registration. */
    CONSUMED
}

