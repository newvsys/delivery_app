package com.delivery.grocery.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.grocery.dto.BulkStockRequest;
import com.delivery.grocery.dto.GroceryCategoryRequest;
import com.delivery.grocery.dto.GroceryCategoryResponse;
import com.delivery.grocery.dto.GroceryProductRequest;
import com.delivery.grocery.dto.GroceryProductResponse;
import com.delivery.grocery.dto.StockUpdateRequest;
import com.delivery.grocery.model.StockStatus;
import com.delivery.grocery.service.GroceryCatalogService;
import com.delivery.storage.dto.FileReferenceRequest;
import com.delivery.user.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Grocery catalog and inventory management of the signed-in fulfilment center (dark store). */
@RestController
@RequestMapping("/v1/fulfilment-centers/me/catalog")
@RequiredArgsConstructor
@PreAuthorize("hasRole('FULFILMENT_CENTER')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Fulfilment center catalog",
        description = "Grocery categories, products (SKUs), stock and images of the signed-in fulfilment center")
public class FulfilmentCenterCatalogController {

    private final GroceryCatalogService catalogService;

    // ---------------------------------------------------------------- categories

    @Operation(summary = "List categories as a tree (including hidden ones) with product counts")
    @GetMapping("/categories")
    public List<GroceryCategoryResponse> categories(@AuthenticationPrincipal Jwt jwt) {
        return catalogService.listCategories(userId(jwt));
    }

    @Operation(summary = "Add a category or subcategory",
            description = "Set parentId to create a subcategory. Upload the image first via POST /v1/uploads "
                    + "(purpose GROCERY_IMAGE).")
    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public GroceryCategoryResponse createCategory(@AuthenticationPrincipal Jwt jwt,
                                                  @Valid @RequestBody GroceryCategoryRequest request) {
        return catalogService.createCategory(userId(jwt), request);
    }

    @Operation(summary = "Update a category (parent, name, description; displayOrder / active / image when given)")
    @PutMapping("/categories/{categoryId}")
    public GroceryCategoryResponse updateCategory(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID categoryId,
                                                  @Valid @RequestBody GroceryCategoryRequest request) {
        return catalogService.updateCategory(userId(jwt), categoryId, request);
    }

    @Operation(summary = "Delete a category without products and subcategories")
    @DeleteMapping("/categories/{categoryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID categoryId) {
        catalogService.deleteCategory(userId(jwt), categoryId);
    }

    // ---------------------------------------------------------------- products

    @Operation(summary = "List products (paged, sorted by name)",
            description = "Filter by category (including its subcategories), text (name, brand, description, SKU) "
                    + "and stock status.")
    @GetMapping("/products")
    public PageResponse<GroceryProductResponse> products(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) UUID categoryId,
            @Parameter(description = "Text in name, brand, description or SKU")
            @RequestParam(required = false) String q,
            @RequestParam(required = false) StockStatus stockStatus,
            @PageableDefault(size = 20) Pageable pageable) {
        return catalogService.listProducts(userId(jwt), categoryId, q, stockStatus, pageable);
    }

    @Operation(summary = "Add a product (SKU)",
            description = "Upload the image first via POST /v1/uploads (purpose GROCERY_IMAGE).")
    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public GroceryProductResponse createProduct(@AuthenticationPrincipal Jwt jwt,
                                                @Valid @RequestBody GroceryProductRequest request) {
        return catalogService.createProduct(userId(jwt), request);
    }

    @Operation(summary = "Get a product")
    @GetMapping("/products/{productId}")
    public GroceryProductResponse product(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID productId) {
        return catalogService.getProduct(userId(jwt), productId);
    }

    @Operation(summary = "Replace a product (null stockQuantity keeps the current stock)")
    @PutMapping("/products/{productId}")
    public GroceryProductResponse updateProduct(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID productId,
                                                @Valid @RequestBody GroceryProductRequest request) {
        return catalogService.updateProduct(userId(jwt), productId, request);
    }

    @Operation(summary = "Delete a product")
    @DeleteMapping("/products/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteProduct(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID productId) {
        catalogService.deleteProduct(userId(jwt), productId);
    }

    @Operation(summary = "Set / replace the product image",
            description = "Upload the image first via POST /v1/uploads (purpose GROCERY_IMAGE).")
    @PutMapping("/products/{productId}/image")
    public GroceryProductResponse updateProductImage(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID productId,
                                                     @Valid @RequestBody FileReferenceRequest request) {
        return catalogService.updateProductImage(userId(jwt), productId, request.fileId());
    }

    @Operation(summary = "Remove the product image")
    @DeleteMapping("/products/{productId}/image")
    public GroceryProductResponse removeProductImage(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID productId) {
        return catalogService.removeProductImage(userId(jwt), productId);
    }

    // ---------------------------------------------------------------- inventory

    @Operation(summary = "Set the stock on hand or adjust it by a delta",
            description = "Send exactly one of quantity (new stock) or adjustBy (e.g. +24 received, -2 damaged).")
    @PatchMapping("/products/{productId}/stock")
    public GroceryProductResponse updateStock(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID productId,
                                              @Valid @RequestBody StockUpdateRequest request) {
        return catalogService.updateStock(userId(jwt), productId, request);
    }

    @Operation(summary = "Set the stock on hand of many products at once (all or nothing)")
    @PutMapping("/stock")
    public List<GroceryProductResponse> bulkUpdateStock(@AuthenticationPrincipal Jwt jwt,
                                                        @Valid @RequestBody BulkStockRequest request) {
        return catalogService.bulkUpdateStock(userId(jwt), request);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

