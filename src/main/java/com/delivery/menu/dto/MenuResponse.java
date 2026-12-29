package com.delivery.menu.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

/** Full menu of an outlet. */
public record MenuResponse(
        UUID vendorId,
        @Schema(description = "Number of items in the response")
        int itemCount,
        List<MenuCategoryResponse> categories) {

    public static MenuResponse of(UUID vendorId, List<MenuCategoryResponse> categories) {
        return new MenuResponse(vendorId, categories.stream().mapToInt(MenuCategoryResponse::itemCount).sum(), categories);
    }
}

