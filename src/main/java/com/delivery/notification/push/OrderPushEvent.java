package com.delivery.notification.push;

import com.delivery.order.model.OrderType;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Snapshot of an order activity for push notifications (published inside the transaction, handled after commit).
 *
 * @param activity       what happened
 * @param status         order status name after the activity
 * @param merchantUserId login of the fulfilment center / food vendor
 */
public record OrderPushEvent(
        Activity activity,
        OrderType orderType,
        UUID orderId,
        String orderNumber,
        String status,
        UUID customerUserId,
        String customerName,
        UUID riderUserId,
        String riderName,
        UUID merchantUserId,
        String merchantName,
        BigDecimal merchantLatitude,
        BigDecimal merchantLongitude,
        BigDecimal totalAmount,
        String paymentMethod,
        String cancelledBy,
        String reason) {

    public enum Activity {
        /** The order moved to a new status. */
        STATUS_CHANGED,
        /** A rider accepted the delivery. */
        RIDER_ASSIGNED,
        /** The rider is at the customer's door: "ready to receive". */
        RIDER_ARRIVED
    }
}

