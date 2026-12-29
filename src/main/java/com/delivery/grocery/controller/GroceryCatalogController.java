package com.delivery.grocery.controller;

import com.delivery.grocery.dto.CatalogProductResponse;
import com.delivery.grocery.dto.CatalogStoreResponse;
import com.delivery.grocery.dto.GroceryCategoryResponse;
import com.delivery.grocery.dto.GrocerySearchResponse;
import com.delivery.grocery.service.GroceryStorefrontService;
import com.delivery.user.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Public instant grocery storefront (Instamart style, no sign-in needed): the dark store serving a location, its
 * categories, product listing / search and product details. Only ACTIVE centers and listed items are returned.
 */
@RestController
@RequestMapping("/v1/catalog/grocery")
@RequiredArgsConstructor
@Tag(name = "Grocery catalog", description = "Public browsing of the instant grocery storefront")
public class GroceryCatalogController {

    private final GroceryStorefrontService storefrontService;

    @Operation(summary = "Dark store that delivers to a location",
            description = "Open stores first, then the closest. 404 GROCERY_NOT_SERVICEABLE when no store covers "
                    + "the location.")
    @GetMapping("/store")
    public CatalogStoreResponse storeFor(@RequestParam double latitude, @RequestParam double longitude) {
        return storefrontService.storeFor(latitude, longitude);
    }

    @Operation(summary = "Search products at the store that delivers to a location",
            description = "Resolves the serving dark store (404 GROCERY_NOT_SERVICEABLE when none) and searches its "
                    + "listed products by name, brand or description. In-stock products come first.")
    @GetMapping("/search")
    public GrocerySearchResponse search(
            @RequestParam double latitude,
            @RequestParam double longitude,
            @Parameter(description = "Search text, at least 2 characters", example = "milk")
            @RequestParam String q,
            @RequestParam(defaultValue = "false") boolean vegOnly,
            @RequestParam(defaultValue = "false") boolean inStockOnly,
            @RequestParam(defaultValue = "RELEVANCE") GroceryStorefrontService.ProductSort sort,
            @PageableDefault(size = 20) Pageable pageable) {
        return storefrontService.searchNear(latitude, longitude, q, vegOnly, inStockOnly, sort, pageable);
    }

    @Operation(summary = "Store details",
            description = "Send the customer's location to also get the distance and delivery time estimate.")
    @GetMapping("/stores/{centerId}")
    public CatalogStoreResponse store(@PathVariable UUID centerId,
                                      @RequestParam(required = false) Double latitude,
                                      @RequestParam(required = false) Double longitude) {
        return storefrontService.getStore(centerId, latitude, longitude);
    }

    @Operation(summary = "Category tree of a store (only categories with listed products)")
    @GetMapping("/stores/{centerId}/categories")
    public List<GroceryCategoryResponse> categories(@PathVariable UUID centerId) {
        return storefrontService.categories(centerId);
    }

    @Operation(summary = "Products of a store (browse / search)",
            description = "Filter by category (including its subcategories) and text (name, brand, description). "
                    + "In-stock products come first.")
    @GetMapping("/stores/{centerId}/products")
    public PageResponse<CatalogProductResponse> products(
            @PathVariable UUID centerId,
            @RequestParam(required = false) UUID categoryId,
            @Parameter(description = "Search text, at least 2 characters")
            @RequestParam(required = false) String q,
            @Parameter(description = "Only VEG products")
            @RequestParam(defaultValue = "false") boolean vegOnly,
            @RequestParam(defaultValue = "false") boolean inStockOnly,
            @RequestParam(defaultValue = "RELEVANCE") GroceryStorefrontService.ProductSort sort,
            @PageableDefault(size = 20) Pageable pageable) {
        return storefrontService.products(centerId, categoryId, q, vegOnly, inStockOnly, sort, pageable);
    }

    @Operation(summary = "Product details")
    @GetMapping("/stores/{centerId}/products/{productId}")
    public CatalogProductResponse product(@PathVariable UUID centerId, @PathVariable UUID productId) {
        return storefrontService.product(centerId, productId);
    }
}

