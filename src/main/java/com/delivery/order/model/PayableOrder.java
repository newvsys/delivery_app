package com.delivery.order.model;

import com.delivery.customer.model.Customer;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** What the payment layer needs from an order (grocery or food) to take, track and refund online payments. */
public interface PayableOrder {

    UUID getId();

    OrderType getOrderType();

    String getOrderNumber();

    Customer getCustomer();

    BigDecimal getTotalAmount();

    Instant getPaymentExpiresAt();
}


