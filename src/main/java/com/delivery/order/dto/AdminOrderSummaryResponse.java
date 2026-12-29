package com.delivery.order.dto;

import com.delivery.order.model.CancelledBy;
import com.delivery.order.model.FoodOrder;
import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.OrderPaymentStatus;
import com.delivery.order.model.OrderType;
import com.delivery.order.model.PaymentMethod;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Row of the admin order list (grocery or food). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AdminOrderSummaryResponse(
        UUID id,
        OrderType orderType,
        String orderNumber,
        @Schema(description = "GroceryOrderStatus / FoodOrderStatus name")
        String status,
        PaymentMethod paymentMethod,
        OrderPaymentStatus paymentStatus,
        @Schema(description = "Fulfilment center (grocery) or food vendor (food)")
        UUID merchantId,
        String merchantName,
        String customerName,
        String customerPhone,
        String city,
        UUID deliveryPersonId,
        int itemCount,
        BigDecimal totalAmount,
        CancelledBy cancelledBy,
        Instant placedAt,
        Instant deliveredAt,
        Instant createdAt) {

    public static AdminOrderSummaryResponse fromGrocery(GroceryOrder o) {
        return new AdminOrderSummaryResponse(o.getId(), OrderType.GROCERY, o.getOrderNumber(), o.getStatus().name(),
                o.getPaymentMethod(), o.getPaymentStatus(), o.getCenter().getId(), o.getCenter().getCenterName(),
                o.getDeliveryName(), o.getDeliveryPhone(), o.getCity(),
                o.getDeliveryPerson() == null ? null : o.getDeliveryPerson().getId(), o.getItemCount(),
                o.getTotalAmount(), o.getCancelledBy(), o.getPlacedAt(), o.getDeliveredAt(), o.getCreatedAt());
    }

    public static AdminOrderSummaryResponse fromFood(FoodOrder o) {
        return new AdminOrderSummaryResponse(o.getId(), OrderType.FOOD, o.getOrderNumber(), o.getStatus().name(),
                o.getPaymentMethod(), o.getPaymentStatus(), o.getVendor().getId(), o.getVendor().getOutletName(),
                o.getDeliveryName(), o.getDeliveryPhone(), o.getCity(),
                o.getDeliveryPerson() == null ? null : o.getDeliveryPerson().getId(), o.getItemCount(),
                o.getTotalAmount(), o.getCancelledBy(), o.getPlacedAt(), o.getDeliveredAt(), o.getCreatedAt());
    }
}

