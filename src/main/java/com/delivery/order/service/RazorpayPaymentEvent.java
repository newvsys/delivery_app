package com.delivery.order.service;

/**
 * A verified Razorpay payment notification relevant for an order: a capture ({@code payment.captured} /
 * {@code order.paid}) or a failed attempt ({@code payment.failed}).
 *
 * @param amount amount in paise as reported by Razorpay ({@code -1} when missing)
 */
public record RazorpayPaymentEvent(
        boolean captured,
        String razorpayOrderId,
        String razorpayPaymentId,
        long amount,
        String errorCode,
        String errorDescription) {
}


