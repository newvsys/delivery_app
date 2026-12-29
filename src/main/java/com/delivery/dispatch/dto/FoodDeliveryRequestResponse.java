package com.delivery.dispatch.dto;

import com.delivery.fleet.model.PostalAddress;
import com.delivery.merchant.model.FoodVendor;
import com.delivery.order.model.FoodOrder;
import com.delivery.order.model.FoodOrderStatus;
import com.delivery.order.model.OrderType;
import com.delivery.order.model.PaymentMethod;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** An unassigned food order near the rider (picked up and delivered on its own, never with grocery orders). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FoodDeliveryRequestResponse(
        UUID orderId,
        String orderNumber,
        @Schema(description = "Always FOOD")
        OrderType orderType,
        FoodOrderStatus status,
        @Schema(description = "true when the restaurant has marked the food ready")
        boolean readyForPickup,
        @Schema(description = "Restaurant's estimate when the food is ready")
        Instant estimatedReadyAt,
        Pickup pickup,
        @Schema(description = "Customer's area (no exact address before accepting)")
        String dropArea,
        @Schema(description = "Rider -> restaurant distance")
        BigDecimal distanceToRestaurantKm,
        @Schema(description = "Restaurant -> customer distance")
        BigDecimal deliveryDistanceKm,
        int itemCount,
        PaymentMethod paymentMethod,
        @Schema(description = "Cash to collect from the customer (0 for prepaid)")
        BigDecimal amountToCollect,
        @Schema(description = "Rider's fee for this delivery")
        BigDecimal payout,
        Instant placedAt) {

    public record Pickup(UUID restaurantId, String restaurantName, String address, BigDecimal latitude,
                         BigDecimal longitude) {

        public static Pickup from(FoodVendor v) {
            return new Pickup(v.getId(), v.getOutletName(), format(v.getAddress()), v.getLatitude(), v.getLongitude());
        }

        private static String format(PostalAddress a) {
            StringBuilder sb = new StringBuilder(a.getAddressLine1());
            if (a.getAddressLine2() != null && !a.getAddressLine2().isBlank()) {
                sb.append(", ").append(a.getAddressLine2());
            }
            return sb.append(", ").append(a.getCity()).append(" ").append(a.getPostalCode()).toString();
        }
    }

    public static FoodDeliveryRequestResponse from(FoodOrder o, BigDecimal distanceToRestaurantKm, BigDecimal payout) {
        return new FoodDeliveryRequestResponse(o.getId(), o.getOrderNumber(), OrderType.FOOD, o.getStatus(),
                o.getStatus() == FoodOrderStatus.READY, o.getEstimatedReadyAt(), Pickup.from(o.getVendor()),
                o.getCity() + " " + o.getPostalCode(), distanceToRestaurantKm, o.getDeliveryDistanceKm(),
                o.getItemCount(), o.getPaymentMethod(), amountToCollect(o), payout, o.getPlacedAt());
    }

    public static BigDecimal amountToCollect(FoodOrder o) {
        return o.getPaymentMethod() == PaymentMethod.CASH_ON_DELIVERY ? o.getTotalAmount() : BigDecimal.ZERO;
    }
}


