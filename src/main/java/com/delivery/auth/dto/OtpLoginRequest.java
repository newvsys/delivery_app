package com.delivery.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.UUID;

/** Step 2 of "login with OTP": the OTP received by SMS. */
public record OtpLoginRequest(
        @Schema(description = "verificationId returned by /v1/auth/login/otp/send")
        @NotNull
        UUID verificationId,
        @Schema(example = "1234")
        @NotBlank
        @Pattern(regexp = "^\\d{4,8}$", message = "must be 4 to 8 digits")
        String otp) {

    /** Never leak the OTP into logs. */
    @Override
    public String toString() {
        return "OtpLoginRequest[verificationId=" + verificationId + ", otp=***]";
    }
}

