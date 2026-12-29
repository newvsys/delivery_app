package com.delivery.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Delivery to the customer's current location (GPS pin) instead of a saved address. Only the coordinates are
 * required; the app should send the reverse-geocoded address and a landmark / flat number when available so the
 * rider can find the door.
 */
public record DeliveryLocationRequest(
        @Schema(example = "12.971599") @NotNull @DecimalMin("-90.0") @DecimalMax("90.0")
        BigDecimal latitude,

        @Schema(example = "77.594566") @NotNull @DecimalMin("-180.0") @DecimalMax("180.0")
        BigDecimal longitude,

        @Schema(description = "Reverse-geocoded street address; default \"Current location\"",
                example = "12, MG Road") @Size(max = 200)
        String addressLine1,

        @Schema(description = "Flat / house no., floor, building", example = "Flat 4B, Rose Apartments") @Size(max = 200)
        String addressLine2,

        @Schema(example = "Opp. City Mall") @Size(max = 100)
        String landmark,

        @Schema(example = "Bengaluru") @Size(max = 100)
        String city,

        @Schema(example = "Karnataka") @Size(max = 100)
        String state,

        @Schema(example = "560001") @Size(max = 10)
        String postalCode,

        @Schema(description = "GPS accuracy reported by the device, in metres (informational)", example = "15")
        Double accuracyMeters) {
}

