package com.delivery.auth.dto;

import com.delivery.verification.model.PhoneVerification;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

/** An OTP was sent to the account's mobile number. The number is masked (the request may use an e-mail). */
public record OtpChallengeResponse(
        @Schema(description = "Pass to the next step (login / reset) and to /v1/phone-verification/resend")
        UUID verificationId,
        @Schema(description = "Mobile number the OTP was sent to, masked", example = "+91******3210")
        String maskedPhone,
        Instant expiresAt) {

    public static OtpChallengeResponse from(PhoneVerification verification) {
        return new OtpChallengeResponse(verification.getId(), mask(verification.getPhone()),
                verification.getExpiresAt());
    }

    /** {@code +919876543210 -> +91******3210}. */
    static String mask(String phone) {
        if (phone == null || phone.length() <= 7) {
            return "******";
        }
        String prefix = phone.startsWith("+91") ? "+91" : phone.substring(0, 3);
        return prefix + "*".repeat(phone.length() - prefix.length() - 4) + phone.substring(phone.length() - 4);
    }
}

