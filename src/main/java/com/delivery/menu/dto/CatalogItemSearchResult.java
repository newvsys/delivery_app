package com.delivery.menu.dto;

/** A dish found by the cross-outlet search, with the outlet that sells it. */
public record CatalogItemSearchResult(MenuItemResponse item, CatalogVendorResponse vendor) {
}

