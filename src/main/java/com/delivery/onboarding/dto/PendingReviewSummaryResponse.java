package com.delivery.onboarding.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Number of accounts awaiting admin review (status PENDING) per account type. */
public record PendingReviewSummaryResponse(
        @Schema(description = "Delivery partners with status PENDING") long deliveryPartners,
        @Schema(description = "Delivery persons with status PENDING") long deliveryPersons,
        @Schema(description = "Food vendors with status PENDING") long foodVendors,
        @Schema(description = "Grocery fulfilment centers with status PENDING") long fulfilmentCenters,
        long total) {
}

