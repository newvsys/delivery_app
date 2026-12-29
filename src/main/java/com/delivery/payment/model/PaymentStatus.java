package com.delivery.payment.model;

public enum PaymentStatus {
    /** Razorpay order created; the customer has not paid yet. */
    CREATED,
    /** Last attempt failed; the customer may retry with the same Razorpay order. */
    FAILED,
    PAID,
    /** The grocery order was cancelled before anything was paid. */
    CANCELLED,
    REFUNDED,
    /** Refund call failed; needs manual follow-up in the Razorpay dashboard. */
    REFUND_FAILED;

    /** Payable: a (re)attempt with this Razorpay order is still possible. */
    public boolean isOpen() {
        return this == CREATED || this == FAILED;
    }
}

