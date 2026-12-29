package com.delivery.menu.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.menu.dto.MenuCategoryRequest;
import com.delivery.menu.dto.MenuCategoryResponse;
import com.delivery.menu.dto.MenuItemRequest;
import com.delivery.menu.dto.MenuItemResponse;
import com.delivery.menu.dto.MenuResponse;
import com.delivery.menu.dto.ReorderRequest;
import com.delivery.menu.dto.StockRequest;
import com.delivery.menu.service.MenuService;
import com.delivery.storage.dto.FileReferenceRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Menu management of the signed-in food vendor (categories, dishes, variants, stock, photos). */
@RestController
@RequestMapping("/v1/food-vendors/me/menu")
@RequiredArgsConstructor
@PreAuthorize("hasRole('FOOD_VENDOR')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Food vendor menu", description = "Menu / catalog management by the signed-in food vendor")
public class FoodVendorMenuController {

    private final MenuService menuService;

    @Operation(summary = "Get the full menu (including hidden and out-of-stock items)")
    @GetMapping
    public MenuResponse menu(@AuthenticationPrincipal Jwt jwt) {
        return menuService.getMyMenu(userId(jwt));
    }

    // ---------------------------------------------------------------- categories

    @Operation(summary = "Add a menu category")
    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public MenuCategoryResponse createCategory(@AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody MenuCategoryRequest request) {
        return menuService.createCategory(userId(jwt), request);
    }

    @Operation(summary = "Get a menu category with its items")
    @GetMapping("/categories/{categoryId}")
    public MenuCategoryResponse category(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID categoryId) {
        return menuService.getCategory(userId(jwt), categoryId);
    }

    @Operation(summary = "Update a menu category (name, description; displayOrder / active when given)")
    @PutMapping("/categories/{categoryId}")
    public MenuCategoryResponse updateCategory(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID categoryId,
                                               @Valid @RequestBody MenuCategoryRequest request) {
        return menuService.updateCategory(userId(jwt), categoryId, request);
    }

    @Operation(summary = "Delete an empty menu category")
    @DeleteMapping("/categories/{categoryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID categoryId) {
        menuService.deleteCategory(userId(jwt), categoryId);
    }

    @Operation(summary = "Reorder the menu categories (send every category id in the new order)")
    @PutMapping("/categories/order")
    public MenuResponse reorderCategories(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReorderRequest request) {
        return menuService.reorderCategories(userId(jwt), request);
    }

    // ---------------------------------------------------------------- items

    @Operation(summary = "Add a menu item (dish), optionally with variants and a photo",
            description = "Upload the photo first via POST /v1/uploads (purpose MENU_ITEM_IMAGE).")
    @PostMapping("/items")
    @ResponseStatus(HttpStatus.CREATED)
    public MenuItemResponse createItem(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody MenuItemRequest request) {
        return menuService.createItem(userId(jwt), request);
    }

    @Operation(summary = "Get a menu item")
    @GetMapping("/items/{itemId}")
    public MenuItemResponse item(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID itemId) {
        return menuService.getItem(userId(jwt), itemId);
    }

    @Operation(summary = "Replace a menu item (the variant list replaces the existing variants)")
    @PutMapping("/items/{itemId}")
    public MenuItemResponse updateItem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID itemId,
                                       @Valid @RequestBody MenuItemRequest request) {
        return menuService.updateItem(userId(jwt), itemId, request);
    }

    @Operation(summary = "Delete a menu item")
    @DeleteMapping("/items/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteItem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID itemId) {
        menuService.deleteItem(userId(jwt), itemId);
    }

    @Operation(summary = "Mark a menu item in stock / out of stock")
    @PatchMapping("/items/{itemId}/stock")
    public MenuItemResponse itemStock(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID itemId,
                                      @Valid @RequestBody StockRequest request) {
        return menuService.setItemStock(userId(jwt), itemId, request.inStock());
    }

    @Operation(summary = "Mark a variant of a menu item in stock / out of stock")
    @PatchMapping("/items/{itemId}/variants/{variantId}/stock")
    public MenuItemResponse variantStock(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID itemId,
                                         @PathVariable UUID variantId, @Valid @RequestBody StockRequest request) {
        return menuService.setVariantStock(userId(jwt), itemId, variantId, request.inStock());
    }

    @Operation(summary = "Set / replace the photo of a menu item",
            description = "Upload the photo first via POST /v1/uploads (purpose MENU_ITEM_IMAGE).")
    @PutMapping("/items/{itemId}/image")
    public MenuItemResponse updateItemImage(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID itemId,
                                            @Valid @RequestBody FileReferenceRequest request) {
        return menuService.updateItemImage(userId(jwt), itemId, request.fileId());
    }

    @Operation(summary = "Remove the photo of a menu item")
    @DeleteMapping("/items/{itemId}/image")
    public MenuItemResponse removeItemImage(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID itemId) {
        return menuService.removeItemImage(userId(jwt), itemId);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

