package com.delivery.menu.controller;

import com.delivery.menu.dto.CatalogItemSearchResult;
import com.delivery.menu.dto.CatalogVendorResponse;
import com.delivery.menu.dto.MenuItemResponse;
import com.delivery.menu.dto.MenuResponse;
import com.delivery.menu.service.CatalogService;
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
 * Public food catalog for customers (no sign-in needed): nearby outlets, storefront, menu and dish search.
 * Only admin-approved (ACTIVE) outlets and listed (active) categories / items are returned.
 */
@RestController
@RequestMapping("/v1/catalog")
@RequiredArgsConstructor
@Tag(name = "Food catalog", description = "Public browsing of food vendor outlets and menus")
public class FoodCatalogController {

    private final CatalogService catalogService;

    @Operation(summary = "Outlets near a location",
            description = "Outlets open now come first, then by distance (or delivery time). Default radius 7 km, max 20 km.")
    @GetMapping("/food-vendors")
    public PageResponse<CatalogVendorResponse> nearby(
            @RequestParam double latitude,
            @RequestParam double longitude,
            @RequestParam(required = false) Double radiusKm,
            @Parameter(description = "Exact cuisine name, case-insensitive, e.g. Biryani")
            @RequestParam(required = false) String cuisine,
            @Parameter(description = "Text in the outlet name or cuisines")
            @RequestParam(required = false) String q,
            @Parameter(description = "Only PURE_VEG outlets")
            @RequestParam(defaultValue = "false") boolean vegOnly,
            @RequestParam(defaultValue = "false") boolean openNow,
            @RequestParam(defaultValue = "DISTANCE") CatalogService.VendorSort sort,
            @PageableDefault(size = 20) Pageable pageable) {
        return catalogService.nearbyVendors(new CatalogService.NearbyQuery(latitude, longitude, radiusKm, cuisine, q,
                vegOnly, openNow, sort), pageable);
    }

    @Operation(summary = "Outlet storefront",
            description = "Send the customer's location to also get the distance and delivery time estimate.")
    @GetMapping("/food-vendors/{vendorId}")
    public CatalogVendorResponse vendor(@PathVariable UUID vendorId,
                                        @RequestParam(required = false) Double latitude,
                                        @RequestParam(required = false) Double longitude) {
        return catalogService.getVendor(vendorId, latitude, longitude);
    }

    @Operation(summary = "Menu of an outlet",
            description = "Listed categories and items in menu order; out-of-stock items are returned last in their "
                    + "category with available=false.")
    @GetMapping("/food-vendors/{vendorId}/menu")
    public MenuResponse menu(@PathVariable UUID vendorId,
                             @Parameter(description = "Only VEG items")
                             @RequestParam(defaultValue = "false") boolean vegOnly) {
        return catalogService.getMenu(vendorId, vegOnly);
    }

    @Operation(summary = "Search dishes in the menu of an outlet (name, description, tags)")
    @GetMapping("/food-vendors/{vendorId}/menu/search")
    public List<MenuItemResponse> searchMenu(@PathVariable UUID vendorId,
                                             @RequestParam String q,
                                             @RequestParam(defaultValue = "false") boolean vegOnly) {
        return catalogService.searchMenu(vendorId, q, vegOnly);
    }

    @Operation(summary = "Search dishes across outlets near a location",
            description = "Matches dish name or description; results are sorted by dish name.")
    @GetMapping("/food-items/search")
    public PageResponse<CatalogItemSearchResult> searchItems(
            @RequestParam String q,
            @RequestParam double latitude,
            @RequestParam double longitude,
            @RequestParam(required = false) Double radiusKm,
            @RequestParam(defaultValue = "false") boolean vegOnly,
            @PageableDefault(size = 20) Pageable pageable) {
        return catalogService.searchItems(q, latitude, longitude, radiusKm, vegOnly, pageable);
    }
}

