package com.delivery.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Adds units of a product to the cart (on top of what is already in it). */
public record AddCartItemRequest(
        @NotNull
        UUID productId,

        @Schema(example = "1")
        @NotNull @Min(1) @Max(1000)
        Integer quantity,

        @Schema(description = "When the cart holds products of another store: true empties it first, otherwise "
                + "409 CART_STORE_MISMATCH")
        Boolean replaceCart) {
}

