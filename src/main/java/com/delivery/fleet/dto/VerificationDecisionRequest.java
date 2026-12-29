package com.delivery.fleet.dto;

import com.delivery.fleet.model.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Admin decision on a delivery partner, delivery person, food vendor or fulfilment center.
 * Allowed changes: PENDING -> ACTIVE / REJECTED, ACTIVE -> SUSPENDED, SUSPENDED -> ACTIVE / REJECTED,
 * REJECTED -> PENDING (re-open) / ACTIVE.
 */
public record VerificationDecisionRequest(
        @Schema(allowableValues = {"ACTIVE", "REJECTED", "SUSPENDED", "PENDING"})
        @NotNull
        VerificationStatus status,

        @Schema(description = "Reason shown to the account holder; required for REJECTED / SUSPENDED")
        @Size(max = 500)
        String note) {
}

