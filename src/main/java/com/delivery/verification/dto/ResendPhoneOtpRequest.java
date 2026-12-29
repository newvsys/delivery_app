package com.delivery.verification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ResendPhoneOtpRequest(
        @Schema(description = "verificationId returned by /send")
        @NotNull
        UUID verificationId) {
}

