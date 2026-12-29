package com.delivery.notification;

import com.delivery.order.model.OrderType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Published (inside the business transaction) whenever a grocery / food order changes its status. It is a plain
 * snapshot, so listeners running after the commit (on another thread) never touch lazy JPA associations.
 *
 * @param status        enum name of the new status, e.g. {@code OUT_FOR_DELIVERY}
 * @param merchantName  fulfilment center / restaurant name
 * @param reason        cancel / delivery failure reason (null otherwise)
 */
public record OrderStatusChangedEvent(
        OrderType orderType,
        UUID orderId,
        String orderNumber,
        String status,
        String customerName,
        String customerEmail,
        String customerPhone,
        String merchantName,
        BigDecimal totalAmount,
        int itemCount,
        String paymentMethod,
        String paymentStatus,
        String deliveryAddress,
        String reason,
        Instant changedAt,
        Instant deliveredAt) {

    public static final String DELIVERED = "DELIVERED";

    /** Delivery confirmation (uses the "delivered" templates). */
    public boolean isDelivered() {
        return DELIVERED.equals(status);
    }
}

