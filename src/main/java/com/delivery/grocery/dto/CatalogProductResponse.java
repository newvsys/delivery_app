package com.delivery.grocery.dto;

import com.delivery.common.util.Pricing;
import com.delivery.grocery.model.GroceryProduct;
import com.delivery.grocery.model.QuantityUnit;
import com.delivery.menu.model.FoodType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Customer-facing product card; stock on hand is not disclosed. */
public record CatalogProductResponse(
        UUID id,
        UUID categoryId,
        String name,
        String brand,
        String description,
        BigDecimal quantityValue,
        QuantityUnit unit,
        @Schema(example = "500 ml")
        String packSize,
        FoodType foodType,
        BigDecimal price,
        BigDecimal mrp,
        @Schema(example = "3")
        Integer discountPercent,
        boolean inStock,
        @Schema(description = "Only a few units left (show \"Only few left\")")
        boolean fewLeft,
        @Schema(description = "Units that can be added to one order right now (0 when out of stock)")
        int maxOrderQuantity,
        List<String> tags,
        String imageUrl) {

    public static CatalogProductResponse from(GroceryProduct p) {
        return new CatalogProductResponse(p.getId(), p.getCategory().getId(), p.getName(), p.getBrand(),
                p.getDescription(), p.getQuantityValue(), p.getUnit(), p.packSize(), p.getFoodType(), p.getPrice(),
                p.getMrp(), Pricing.discountPercent(p.getMrp(), p.getPrice()), p.isInStock(), p.isLowStock(),
                p.maxOrderQuantity(), List.copyOf(p.getTags()), p.getImageUrl());
    }
}

