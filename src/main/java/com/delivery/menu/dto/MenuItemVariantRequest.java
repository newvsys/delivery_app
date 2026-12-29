package com.delivery.menu.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/** A portion / size option of a menu item, e.g. Half / Full or 250 ml / 500 ml. */
public record MenuItemVariantRequest(
        @Schema(description = "Id of an existing variant to keep (omit for a new variant)")
        UUID id,

        @Schema(example = "Full")
        @NotBlank @Size(max = 60)
        String name,

        @Schema(description = "Selling price", example = "329.00")
        @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
        BigDecimal price,

        @Schema(description = "Optional strike-through price, must be at least the selling price", example = "379.00")
        @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
        BigDecimal mrp,

        @Schema(description = "Defaults to true", example = "true")
        Boolean inStock,

        @Schema(description = "Pre-selected variant; the item price is taken from it (first variant if none is marked)",
                example = "true")
        Boolean defaultVariant) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "mrp must not be lower than price")
    public boolean isMrpValid() {
        return mrp == null || price == null || mrp.compareTo(price) >= 0;
    }
}

