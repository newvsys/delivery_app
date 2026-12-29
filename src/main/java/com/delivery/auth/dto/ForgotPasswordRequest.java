package com.delivery.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Step 1 of "forgot password": the account's e-mail or mobile number. The OTP goes to the account's mobile. */
public record ForgotPasswordRequest(
        @Schema(description = "E-mail address or mobile number of the account", example = "9876543210")
        @NotBlank
        @Size(max = 254)
        String identifier) {
}

