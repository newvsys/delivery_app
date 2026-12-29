package com.delivery.order.dto;

import com.delivery.payment.dto.RazorpayCheckoutResponse;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/** Result of checkout: the order and, for online payment, the Razorpay checkout options. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CheckoutResponse(
        GroceryOrderResponse order,
        @Schema(description = "Only for paymentMethod=ONLINE")
        RazorpayCheckoutResponse payment) {
}

