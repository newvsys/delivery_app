package com.delivery.order.model;

/** Money state of a grocery order. */
public enum OrderPaymentStatus {
    /** Online: awaiting payment; cash on delivery: collected on delivery. */
    PENDING,
    PAID,
    /** Cancelled before any money was collected. */
    VOID,
    /** Refund could not be issued automatically; needs manual follow-up. */
    REFUND_PENDING,
    REFUNDED
}

