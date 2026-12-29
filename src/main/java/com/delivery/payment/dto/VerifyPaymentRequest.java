package com.delivery.payment.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Response of the Razorpay checkout success handler. Both camelCase and Razorpay's snake_case names
 * ({@code razorpay_order_id}, ...) are accepted.
 */
public record VerifyPaymentRequest(
        @Schema(example = "order_Nx1y2z3")
        @JsonAlias("razorpay_order_id")
        @NotBlank @Size(max = 50)
        String razorpayOrderId,

        @Schema(example = "pay_Nx1y2z3")
        @JsonAlias("razorpay_payment_id")
        @NotBlank @Size(max = 50)
        String razorpayPaymentId,

        @JsonAlias("razorpay_signature")
        @NotBlank @Size(max = 200)
        String razorpaySignature) {
}

