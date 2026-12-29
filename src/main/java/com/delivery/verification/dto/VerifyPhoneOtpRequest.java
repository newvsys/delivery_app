package com.delivery.verification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.UUID;

public record VerifyPhoneOtpRequest(
        @Schema(description = "verificationId returned by /send")
        @NotNull
        UUID verificationId,

        @Schema(example = "1234")
        @NotBlank
        @Pattern(regexp = "^\\d{4,8}$", message = "must be 4 to 8 digits")
        String otp) {

    /** Never leak the OTP into logs. */
    @Override
    public String toString() {
        return "VerifyPhoneOtpRequest[verificationId=" + verificationId + ", otp=***]";
    }
}

