package com.delivery.order.dto;

import com.delivery.menu.model.FoodType;
import com.delivery.order.service.GroceryPricing;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** The customer's grocery cart with live prices, availability and the bill. */
public record CartResponse(
        @Schema(description = "Store of the products in the cart; null for an empty cart")
        Store store,
        List<Item> items,
        @Schema(description = "Total units of the available items")
        int itemCount,
        @Schema(description = "Bill of the available items")
        GroceryPricing.Bill bill,
        boolean canCheckout,
        List<Issue> issues,
        @Schema(description = "The same issues with a customer-friendly message to display (e.g. \"Add items worth ₹26 "
                + "more to place the order (minimum order ₹99).\")")
        List<IssueMessage> issueMessages) {

    public record IssueMessage(Issue code, String message) {
    }

    public record Store(UUID id, String centerName, String imageUrl, boolean openNow) {
    }

    public record Item(
            UUID productId,
            String name,
            String brand,
            @Schema(example = "500 ml")
            String packSize,
            String imageUrl,
            FoodType foodType,
            BigDecimal unitPrice,
            BigDecimal unitMrp,
            int quantity,
            BigDecimal lineTotal,
            boolean available,
            @Schema(description = "Units that can be ordered right now")
            int maxOrderQuantity,
            @Schema(description = "Why the item cannot be ordered as is; null when available")
            ItemIssue issue) {
    }

    public enum ItemIssue {
        /** Product removed from the storefront. */
        NOT_AVAILABLE,
        OUT_OF_STOCK,
        /** Fewer units available than in the cart; reduce to maxOrderQuantity. */
        QUANTITY_EXCEEDS_AVAILABLE
    }

    public enum Issue {
        EMPTY,
        STORE_CLOSED,
        ITEMS_UNAVAILABLE,
        MIN_ORDER_VALUE_NOT_MET
    }
}

