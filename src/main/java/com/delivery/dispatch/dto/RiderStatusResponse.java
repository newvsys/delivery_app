package com.delivery.dispatch.dto;

import com.delivery.fleet.model.AvailabilityStatus;
import com.delivery.fleet.model.DeliveryPerson;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

/** Rider's duty status. */
public record RiderStatusResponse(
        AvailabilityStatus availabilityStatus,
        BigDecimal latitude,
        BigDecimal longitude,
        Instant lastLocationAt,
        @Schema(description = "Orders currently assigned and not yet delivered")
        long activeDeliveries,
        int totalDeliveries) {

    public static RiderStatusResponse from(DeliveryPerson p, long activeDeliveries) {
        return new RiderStatusResponse(p.getAvailabilityStatus(), p.getCurrentLatitude(), p.getCurrentLongitude(),
                p.getLastLocationAt(), activeDeliveries, p.getTotalDeliveries());
    }
}

