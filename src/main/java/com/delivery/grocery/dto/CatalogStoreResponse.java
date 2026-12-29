package com.delivery.grocery.dto;

import com.delivery.merchant.model.FulfilmentCenter;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.UUID;

/** Customer-facing view of the dark store that serves a location; no legal, KYC or payout details. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CatalogStoreResponse(
        UUID id,
        String centerName,
        String imageUrl,
        String city,
        LocalTime openingTime,
        LocalTime closingTime,
        @Schema(description = "Accepting orders and within opening hours right now")
        boolean openNow,
        @Schema(description = "Straight-line distance from the given location (only when a location is given)")
        BigDecimal distanceKm,
        @Schema(description = "Delivery time estimate in minutes: dispatch + travel (only when a location is given)")
        Integer estimatedDeliveryMinutes) {

    public static CatalogStoreResponse from(FulfilmentCenter c, boolean openNow, BigDecimal distanceKm,
                                            Integer estimatedDeliveryMinutes) {
        return new CatalogStoreResponse(c.getId(), c.getCenterName(), c.getImageUrl(), c.getAddress().getCity(),
                c.getOpeningTime(), c.getClosingTime(), openNow, distanceKm, estimatedDeliveryMinutes);
    }
}

