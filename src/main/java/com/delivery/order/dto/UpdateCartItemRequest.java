package com.delivery.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Sets the quantity of a product in the cart; 0 removes it. */
public record UpdateCartItemRequest(
        @Schema(example = "2")
        @NotNull @Min(0) @Max(1000)
        Integer quantity) {
}

