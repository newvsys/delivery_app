package com.delivery.menu.dto;

import com.delivery.menu.model.MenuCategory;

import java.util.List;
import java.util.UUID;

/** A menu category with its items (in menu order). */
public record MenuCategoryResponse(
        UUID id,
        String name,
        String description,
        int displayOrder,
        boolean active,
        int itemCount,
        List<MenuItemResponse> items) {

    public static MenuCategoryResponse from(MenuCategory c, List<MenuItemResponse> items) {
        return new MenuCategoryResponse(c.getId(), c.getName(), c.getDescription(), c.getDisplayOrder(), c.isActive(),
                items.size(), items);
    }
}

