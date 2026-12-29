package com.delivery.dispatch.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Hand-over at the customer's door. */
public record DeliverRequest(
        @Schema(description = "4-digit code shown in the customer's app", example = "4821")
        @NotBlank @Pattern(regexp = "^\\d{4}$", message = "must be the 4-digit delivery code")
        String otp,

        @Schema(description = "Cash on delivery: must be true once the cash amount was collected")
        Boolean cashCollected) {
}

