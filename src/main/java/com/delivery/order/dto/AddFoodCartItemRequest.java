package com.delivery.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Adds units of a dish (in one portion) to the food cart, on top of what is already in it. */
public record AddFoodCartItemRequest(
        @NotNull
        UUID menuItemId,

        @Schema(description = "Portion (e.g. Half / Full) for dishes with variants; the default portion when omitted")
        UUID variantId,

        @Schema(example = "1")
        @NotNull @Min(1) @Max(100)
        Integer quantity,

        @Schema(description = "When the cart holds dishes of another restaurant: true empties it first, otherwise "
                + "409 CART_VENDOR_MISMATCH")
        Boolean replaceCart) {
}


