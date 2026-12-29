package com.delivery.menu.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Mark an item or variant in stock / out of stock (sold out for today). */
public record StockRequest(
        @Schema(example = "false")
        @NotNull
        Boolean inStock) {
}

