package com.delivery.order.dto;

import com.delivery.order.model.OrderPaymentStatus;
import com.delivery.order.model.PaymentMethod;

import java.time.Instant;
import java.util.UUID;

/**
 * Optional filters of the admin order lists; all null = every order.
 *
 * @param merchantId   fulfilment center id (grocery) / food vendor id (food)
 * @param orderNumber  exact order number (case-insensitive)
 * @param phone        customer's delivery phone (exact, E.164)
 * @param from         created at or after
 * @param to           created before
 */
public record AdminOrderFilter(
        PaymentMethod paymentMethod,
        OrderPaymentStatus paymentStatus,
        UUID merchantId,
        UUID deliveryPersonId,
        String orderNumber,
        String phone,
        Instant from,
        Instant to) {
}

