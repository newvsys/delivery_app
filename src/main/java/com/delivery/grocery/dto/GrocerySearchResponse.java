package com.delivery.grocery.dto;

import com.delivery.user.dto.PageResponse;

/** Product search at the dark store that delivers to the customer's location. */
public record GrocerySearchResponse(
        CatalogStoreResponse store,
        PageResponse<CatalogProductResponse> products) {
}

