package com.delivery.grocery.dto;

import com.delivery.grocery.model.GroceryCategory;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

/** A grocery category with its subcategories (top-level categories only have subcategories). */
public record GroceryCategoryResponse(
        UUID id,
        UUID parentId,
        String name,
        String description,
        int displayOrder,
        boolean active,
        String imageUrl,
        @Schema(description = "Products directly in this category plus those in its subcategories")
        long productCount,
        List<GroceryCategoryResponse> subcategories) {

    public static GroceryCategoryResponse from(GroceryCategory c, long productCount,
                                               List<GroceryCategoryResponse> subcategories) {
        return new GroceryCategoryResponse(c.getId(), c.getParentId(), c.getName(), c.getDescription(),
                c.getDisplayOrder(), c.isActive(), c.getImageUrl(), productCount, subcategories);
    }
}

