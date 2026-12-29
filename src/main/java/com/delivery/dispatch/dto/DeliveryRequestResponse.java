package com.delivery.dispatch.dto;

import com.delivery.fleet.model.PostalAddress;
import com.delivery.merchant.model.FulfilmentCenter;
import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.GroceryOrderStatus;
import com.delivery.order.model.OrderType;
import com.delivery.order.model.PaymentMethod;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** An unassigned order near the rider that is ready to be taken (no customer contact details before accepting). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DeliveryRequestResponse(
        UUID orderId,
        String orderNumber,
        @Schema(description = "GROCERY (food requests are listed separately)")
        OrderType orderType,
        GroceryOrderStatus status,
        @Schema(description = "true when the store has already packed the order")
        boolean readyForPickup,
        Pickup pickup,
        @Schema(description = "Customer's area (no exact address before accepting)")
        String dropArea,
        @Schema(description = "Rider -> store distance")
        BigDecimal distanceToStoreKm,
        @Schema(description = "Store -> customer distance")
        BigDecimal deliveryDistanceKm,
        int itemCount,
        PaymentMethod paymentMethod,
        @Schema(description = "Cash to collect from the customer (0 for prepaid)")
        BigDecimal amountToCollect,
        @Schema(description = "Rider's fee for this delivery")
        BigDecimal payout,
        Instant placedAt) {

    public record Pickup(UUID storeId, String storeName, String address, BigDecimal latitude, BigDecimal longitude) {

        public static Pickup from(FulfilmentCenter c) {
            return new Pickup(c.getId(), c.getCenterName(), format(c.getAddress()), c.getLatitude(), c.getLongitude());
        }

        private static String format(PostalAddress a) {
            StringBuilder sb = new StringBuilder(a.getAddressLine1());
            if (a.getAddressLine2() != null && !a.getAddressLine2().isBlank()) {
                sb.append(", ").append(a.getAddressLine2());
            }
            return sb.append(", ").append(a.getCity()).append(" ").append(a.getPostalCode()).toString();
        }
    }

    public static DeliveryRequestResponse from(GroceryOrder o, BigDecimal distanceToStoreKm, BigDecimal payout) {
        return new DeliveryRequestResponse(o.getId(), o.getOrderNumber(), OrderType.GROCERY, o.getStatus(),
                o.getStatus() == GroceryOrderStatus.PACKED, Pickup.from(o.getCenter()),
                o.getCity() + " " + o.getPostalCode(), distanceToStoreKm, o.getDeliveryDistanceKm(), o.getItemCount(),
                o.getPaymentMethod(), amountToCollect(o), payout, o.getPlacedAt());
    }

    public static BigDecimal amountToCollect(GroceryOrder o) {
        return o.getPaymentMethod() == PaymentMethod.CASH_ON_DELIVERY ? o.getTotalAmount() : BigDecimal.ZERO;
    }
}


