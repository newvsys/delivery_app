package com.delivery.order.dto;

import com.delivery.order.model.FoodOrder;
import com.delivery.order.model.FoodOrderStatus;
import com.delivery.order.model.OrderPaymentStatus;
import com.delivery.order.model.OrderType;
import com.delivery.order.model.PaymentMethod;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Row of a food order list (customer history / restaurant queue). */
public record FoodOrderSummaryResponse(
        UUID id,
        String orderNumber,
        OrderType orderType,
        FoodOrderStatus status,
        PaymentMethod paymentMethod,
        OrderPaymentStatus paymentStatus,
        UUID restaurantId,
        String restaurantName,
        int itemCount,
        BigDecimal totalAmount,
        Instant createdAt) {

    public static FoodOrderSummaryResponse from(FoodOrder o) {
        return new FoodOrderSummaryResponse(o.getId(), o.getOrderNumber(), OrderType.FOOD, o.getStatus(),
                o.getPaymentMethod(), o.getPaymentStatus(), o.getVendor().getId(), o.getVendor().getOutletName(),
                o.getItemCount(), o.getTotalAmount(), o.getCreatedAt());
    }
}


