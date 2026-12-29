package com.delivery.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Restaurant accepts a new order. */
public record AcceptFoodOrderRequest(
        @Schema(description = "Minutes until the food is ready for pickup; the outlet's average preparation time "
                + "when omitted", example = "20")
        @Min(1) @Max(180)
        Integer preparationMinutes) {
}


