package com.delivery.support.bot;

import com.delivery.order.model.OrderType;

import java.time.Instant;
import java.util.UUID;

/** What the chatbot may tell a customer about one of their orders. */
public record OrderSnapshot(OrderType type, UUID id, String orderNumber, String status, boolean cancellable,
                            boolean finished, String paymentMethod, String paymentStatus, Instant createdAt) {
}

