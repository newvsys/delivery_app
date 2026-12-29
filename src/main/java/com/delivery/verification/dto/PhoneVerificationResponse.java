package com.delivery.verification.dto;

import com.delivery.verification.model.PhoneVerification;
import com.delivery.verification.model.PhoneVerificationStatus;

import java.time.Instant;
import java.util.UUID;

public record PhoneVerificationResponse(
        UUID verificationId,
        String phone,
        PhoneVerificationStatus status,
        Instant expiresAt) {

    public static PhoneVerificationResponse from(PhoneVerification verification) {
        return new PhoneVerificationResponse(verification.getId(), verification.getPhone(),
                verification.getStatus(), verification.getExpiresAt());
    }
}

