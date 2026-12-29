package com.delivery.menu.dto;

import com.delivery.menu.model.FoodType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Create / replace a menu item (dish). Upload the photo first via {@code POST /v1/uploads} (purpose MENU_ITEM_IMAGE).
 * The variant list replaces the existing variants; send {@code id} to keep a variant's id (e.g. for open carts).
 */
public record MenuItemRequest(
        @NotNull
        UUID categoryId,

        @Schema(example = "Chicken Dum Biryani")
        @NotBlank @Size(max = 150)
        String name,

        @Schema(example = "Aromatic basmati rice layered with tender chicken, slow cooked on dum")
        @Size(max = 500)
        String description,

        @NotNull
        FoodType foodType,

        @Schema(description = "Selling price; required unless variants are given (then the default variant's price is used)",
                example = "249.00")
        @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
        BigDecimal price,

        @Schema(description = "Optional strike-through price, must be at least the selling price", example = "299.00")
        @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
        BigDecimal mrp,

        @Schema(description = "Number of people the portion serves", example = "1")
        @Min(1) @Max(50)
        Integer serves,

        @Schema(description = "Overrides the outlet's average preparation time", example = "25")
        @Min(1) @Max(180)
        Integer preparationMinutes,

        @Schema(example = "[\"Spicy\", \"Chef's special\"]")
        @Size(max = 10)
        List<@NotBlank @Size(max = 30) @Pattern(regexp = "^[^,]+$", message = "must not contain commas") String> tags,

        @Schema(example = "true")
        Boolean bestseller,

        @Schema(example = "false")
        Boolean recommended,

        @Schema(description = "Defaults to true", example = "true")
        Boolean inStock,

        @Schema(description = "false hides the item from customers; defaults to true", example = "true")
        Boolean active,

        @Schema(description = "Position inside the category (lower first)", example = "0")
        @Min(0) @Max(10_000)
        Integer displayOrder,

        @Schema(description = "Optional fileId of an uploaded MENU_ITEM_IMAGE; on update, a different fileId replaces the "
                + "photo and null keeps the current one")
        UUID imageFileId,

        @Size(max = 10)
        List<@Valid @NotNull MenuItemVariantRequest> variants) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "price is required when no variants are given")
    public boolean isPriceGiven() {
        return price != null || hasVariants();
    }

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "mrp must not be lower than price")
    public boolean isMrpValid() {
        return mrp == null || price == null || mrp.compareTo(price) >= 0;
    }

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "variant names must be unique and at most one variant can be the default")
    public boolean isVariantsValid() {
        if (!hasVariants()) {
            return true;
        }
        Set<String> names = new HashSet<>();
        long defaults = 0;
        for (MenuItemVariantRequest v : variants) {
            if (v == null || v.name() == null) {
                continue;
            }
            if (!names.add(v.name().trim().toLowerCase(Locale.ROOT))) {
                return false;
            }
            if (Boolean.TRUE.equals(v.defaultVariant())) {
                defaults++;
            }
        }
        return defaults <= 1;
    }

    public boolean hasVariants() {
        return variants != null && !variants.isEmpty();
    }
}

