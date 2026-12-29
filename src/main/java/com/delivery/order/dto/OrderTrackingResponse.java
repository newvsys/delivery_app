package com.delivery.order.dto;

import com.delivery.order.model.OrderType;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Live tracking of an order for the customer (poll every {@code pollAfterSeconds}). The rider's location is only
 * shared while the rider is working on this order (assigned, not yet delivered / failed / cancelled).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record OrderTrackingResponse(
        UUID orderId,
        String orderNumber,
        OrderType orderType,
        String status,
        @Schema(description = "WAITING_FOR_RIDER, RIDER_TO_PICKUP, RIDER_TO_CUSTOMER, ARRIVED, DELIVERED, CLOSED")
        Phase phase,
        @Schema(description = "True while the rider's live location is shared")
        boolean liveTracking,
        Rider rider,
        @Schema(description = "Rider's last GPS position (only while live tracking)")
        Point riderLocation,
        @Schema(description = "Store / restaurant")
        Point pickup,
        @Schema(description = "Delivery location")
        Point destination,
        @Schema(description = "Straight-line km rider -> store (before pickup)")
        BigDecimal distanceToPickupKm,
        @Schema(description = "Straight-line km rider -> customer (after pickup) / store -> customer (before)")
        BigDecimal distanceToCustomerKm,
        @Schema(description = "Rough minutes until the order reaches the customer")
        Integer etaMinutes,
        Instant assignedAt,
        Instant pickedUpAt,
        Instant arrivedAt,
        Instant deliveredAt,
        @Schema(description = "Suggested polling interval; null when tracking is over")
        Integer pollAfterSeconds) {

    public enum Phase { WAITING_FOR_RIDER, RIDER_TO_PICKUP, RIDER_TO_CUSTOMER, ARRIVED, DELIVERED, CLOSED }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Rider(UUID id, String name, String phone, String photoUrl) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Point(String name, String address, BigDecimal latitude, BigDecimal longitude,
                       @Schema(description = "When the rider's position was reported")
                       Instant updatedAt,
                       @Schema(description = "True when the rider has not reported a position for a while")
                       Boolean stale) {
    }
}

