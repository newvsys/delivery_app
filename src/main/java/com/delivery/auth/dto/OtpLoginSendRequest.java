package com.delivery.auth.dto;

import com.delivery.common.validation.PhoneNumber;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/** Step 1 of "login with OTP": the registered mobile number. */
public record OtpLoginSendRequest(
        @Schema(description = "Registered mobile number; +91 is added if no country code is given", example = "9876543210")
        @NotBlank
        @PhoneNumber
        String phone) {
}

