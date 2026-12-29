package com.delivery.grocery.dto;

import com.delivery.common.util.Pricing;
import com.delivery.grocery.model.GroceryProduct;
import com.delivery.grocery.model.QuantityUnit;
import com.delivery.grocery.model.StorageType;
import com.delivery.menu.model.FoodType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Full product view for the fulfilment center (including inventory). */
public record GroceryProductResponse(
        UUID id,
        UUID categoryId,
        String name,
        String brand,
        String description,
        String sku,
        String barcode,
        BigDecimal quantityValue,
        QuantityUnit unit,
        @Schema(example = "500 ml")
        String packSize,
        StorageType storageType,
        FoodType foodType,
        BigDecimal price,
        BigDecimal mrp,
        Integer discountPercent,
        int stockQuantity,
        int lowStockThreshold,
        boolean inStock,
        boolean lowStock,
        Integer maxPerOrder,
        List<String> tags,
        boolean active,
        int displayOrder,
        String imageUrl,
        Instant updatedAt) {

    public static GroceryProductResponse from(GroceryProduct p) {
        return new GroceryProductResponse(p.getId(), p.getCategory().getId(), p.getName(), p.getBrand(),
                p.getDescription(), p.getSku(), p.getBarcode(), p.getQuantityValue(), p.getUnit(), p.packSize(),
                p.getStorageType(), p.getFoodType(), p.getPrice(), p.getMrp(),
                Pricing.discountPercent(p.getMrp(), p.getPrice()), p.getStockQuantity(), p.getLowStockThreshold(),
                p.isInStock(), p.isLowStock(), p.getMaxPerOrder(), List.copyOf(p.getTags()), p.isActive(),
                p.getDisplayOrder(), p.getImageUrl(), p.getUpdatedAt());
    }
}

