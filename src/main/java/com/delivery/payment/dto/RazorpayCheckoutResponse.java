package com.delivery.payment.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * Options for the Razorpay Checkout (web: checkout.js, Android / iOS SDK). Pass them to the checkout; on success
 * send the handler response to {@code POST .../payment/verify}.
 */
public record RazorpayCheckoutResponse(
        @Schema(description = "Razorpay key id (option \"key\")", example = "rzp_test_xxxxxxxx")
        String keyId,
        @Schema(description = "Razorpay order id (option \"order_id\")", example = "order_Nx1y2z3")
        String razorpayOrderId,
        @Schema(description = "Amount in the smallest currency unit, i.e. paise (option \"amount\")", example = "24500")
        long amount,
        @Schema(example = "INR")
        String currency,
        @Schema(description = "Merchant name (option \"name\")")
        String name,
        @Schema(description = "Option \"description\"", example = "Order G261223-K7M2QX")
        String description,
        Prefill prefill,
        @Schema(description = "Pay before this time; the order is cancelled afterwards")
        Instant expiresAt) {

    public record Prefill(String name, String email, String contact) {
    }
}

