package com.delivery.grocery.dto;

import com.delivery.grocery.model.QuantityUnit;
import com.delivery.grocery.model.StorageType;
import com.delivery.menu.model.FoodType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Create / replace a grocery product (one SKU). Upload the image first via {@code POST /v1/uploads}
 * (purpose GROCERY_IMAGE).
 */
public record GroceryProductRequest(
        @NotNull
        UUID categoryId,

        @Schema(example = "Amul Taaza Toned Fresh Milk")
        @NotBlank @Size(max = 150)
        String name,

        @Schema(example = "Amul")
        @Size(max = 100)
        String brand,

        @Size(max = 1000)
        String description,

        @Schema(description = "Stock keeping unit, unique in this center (stored upper case)", example = "AMUL-TAAZA-500ML")
        @NotBlank
        @Pattern(regexp = "^[A-Za-z0-9._-]{1,40}$", message = "must be 1-40 letters, digits, '.', '_' or '-'")
        String sku,

        @Schema(description = "EAN / UPC barcode", example = "8901262150231")
        @Pattern(regexp = "^\\d{8,14}$", message = "must be 8-14 digits")
        String barcode,

        @Schema(description = "Pack size amount", example = "500")
        @NotNull @DecimalMin(value = "0.001") @DecimalMax("100000") @Digits(integer = 7, fraction = 3)
        BigDecimal quantityValue,

        @Schema(example = "ML")
        @NotNull
        QuantityUnit unit,

        @Schema(description = "CHILLED / FROZEN require matching storage at the center", example = "CHILLED")
        @NotNull
        StorageType storageType,

        @Schema(description = "Veg / non-veg / egg marker for food products; omit for non-food products")
        FoodType foodType,

        @Schema(description = "Selling price", example = "27.00")
        @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
        BigDecimal price,

        @Schema(description = "Printed MRP, must be at least the selling price", example = "28.00")
        @DecimalMin("0.00") @Digits(integer = 8, fraction = 2)
        BigDecimal mrp,

        @Schema(description = "Units on hand; on update null keeps the current stock (use the stock endpoints)",
                example = "120")
        @Min(0) @Max(1_000_000)
        Integer stockQuantity,

        @Schema(description = "Low stock alert level; defaults to 5", example = "10")
        @Min(0) @Max(100_000)
        Integer lowStockThreshold,

        @Schema(description = "Max units per customer order (omit for no limit)", example = "6")
        @Min(1) @Max(1_000)
        Integer maxPerOrder,

        @Schema(example = "[\"Fresh\", \"Toned\"]")
        @Size(max = 10)
        List<@NotBlank @Size(max = 30) @Pattern(regexp = "^[^,]+$", message = "must not contain commas") String> tags,

        @Schema(description = "false hides the product from customers; defaults to true")
        Boolean active,

        @Schema(description = "Position inside the category (lower first)", example = "0")
        @Min(0) @Max(100_000)
        Integer displayOrder,

        @Schema(description = "Optional fileId of an uploaded GROCERY_IMAGE; on update, a different fileId replaces "
                + "the image and null keeps the current one")
        UUID imageFileId) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "mrp must not be lower than price")
    public boolean isMrpValid() {
        return mrp == null || price == null || mrp.compareTo(price) >= 0;
    }
}

