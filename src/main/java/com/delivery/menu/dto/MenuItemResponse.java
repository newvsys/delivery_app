package com.delivery.menu.dto;

import com.delivery.common.util.Pricing;
import com.delivery.menu.model.FoodType;
import com.delivery.menu.model.MenuItem;
import com.delivery.menu.model.MenuItemVariant;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A menu item as shown to the vendor and to customers. */
public record MenuItemResponse(
        UUID id,
        UUID categoryId,
        String name,
        String description,
        FoodType foodType,
        @Schema(description = "Selling price (of the default variant when the item has variants)")
        BigDecimal price,
        @Schema(description = "Strike-through price (null if none)")
        BigDecimal mrp,
        @Schema(description = "Whole-number discount of price against mrp (null if none)", example = "16")
        Integer discountPercent,
        Integer serves,
        Integer preparationMinutes,
        List<String> tags,
        boolean bestseller,
        boolean recommended,
        boolean inStock,
        boolean active,
        @Schema(description = "Can be ordered now: listed, in stock and at least one variant in stock")
        boolean available,
        int displayOrder,
        @Schema(description = "Public photo URL (null if not set)")
        String imageUrl,
        List<Variant> variants,
        Instant updatedAt) {

    public record Variant(UUID id, String name, BigDecimal price, BigDecimal mrp, Integer discountPercent,
                          boolean inStock, boolean defaultVariant, int displayOrder) {

        static Variant from(MenuItemVariant v) {
            return new Variant(v.getId(), v.getName(), v.getPrice(), v.getMrp(),
                    MenuItemResponse.discountPercent(v.getMrp(), v.getPrice()),
                    v.isInStock(), v.isDefaultVariant(), v.getDisplayOrder());
        }
    }

    public static MenuItemResponse from(MenuItem i) {
        return new MenuItemResponse(i.getId(), i.getCategory().getId(), i.getName(), i.getDescription(), i.getFoodType(),
                i.getPrice(), i.getMrp(), discountPercent(i.getMrp(), i.getPrice()), i.getServes(),
                i.getPreparationMinutes(), List.copyOf(i.getTags()), i.isBestseller(), i.isRecommended(), i.isInStock(),
                i.isActive(), i.isAvailable(), i.getDisplayOrder(), i.getImageUrl(),
                i.getVariants().stream().map(Variant::from).toList(), i.getUpdatedAt());
    }

    static Integer discountPercent(BigDecimal mrp, BigDecimal price) {
        return Pricing.discountPercent(mrp, price);
    }
}


