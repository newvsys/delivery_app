package com.delivery.payment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Details of the Razorpay checkout {@code payment.failed} event, reported by the app (for history / support). */
public record PaymentFailureRequest(
        @Schema(example = "order_Nx1y2z3")
        @NotBlank @Size(max = 50)
        String razorpayOrderId,

        @Schema(description = "error.metadata.payment_id", example = "pay_Nx1y2z3")
        @Size(max = 50)
        String razorpayPaymentId,

        @Schema(description = "error.code", example = "BAD_REQUEST_ERROR")
        @Size(max = 100)
        String code,

        @Schema(description = "error.description", example = "Payment declined by bank")
        @Size(max = 500)
        String description) {
}

