package com.delivery.onboarding.dto;

import com.delivery.fleet.model.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

/** Onboarding / approval status of the signed-in delivery partner, rider, food vendor or fulfilment center. */
public record OnboardingStatusResponse(
        @Schema(example = "FOOD_VENDOR", allowableValues = {"DELIVERY_PARTNER", "DELIVERY_PERSON", "FOOD_VENDOR", "FULFILMENT_CENTER"})
        String accountType,
        UUID accountId,
        @Schema(description = "Business / outlet / center name, or the rider's name")
        String displayName,
        @Schema(description = "PENDING until an administrator approves; ACTIVE once approved")
        VerificationStatus status,
        @Schema(description = "True only when ACTIVE: the account can operate (accept orders, manage riders, ...)")
        boolean canOperate,
        @Schema(description = "Administrator's note, e.g. the reason for a rejection or suspension")
        String verificationNote,
        Instant verifiedAt,
        DocumentSummary documents,
        @Schema(description = "Human readable explanation of the status and the next step")
        String message) {

    public record DocumentSummary(int total, int pending, int verified, int rejected) {
    }
}

