package com.delivery.order.dto;

import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.GroceryOrderStatus;
import com.delivery.order.model.OrderPaymentStatus;
import com.delivery.order.model.PaymentMethod;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Row of the customer's order history. */
public record GroceryOrderSummaryResponse(
        UUID id,
        String orderNumber,
        GroceryOrderStatus status,
        PaymentMethod paymentMethod,
        OrderPaymentStatus paymentStatus,
        UUID storeId,
        String storeName,
        int itemCount,
        BigDecimal totalAmount,
        Instant createdAt) {

    public static GroceryOrderSummaryResponse from(GroceryOrder o) {
        return new GroceryOrderSummaryResponse(o.getId(), o.getOrderNumber(), o.getStatus(), o.getPaymentMethod(),
                o.getPaymentStatus(), o.getCenter().getId(), o.getCenter().getCenterName(), o.getItemCount(),
                o.getTotalAmount(), o.getCreatedAt());
    }
}

