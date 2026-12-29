package com.delivery.order.dto;

import com.delivery.menu.model.FoodType;
import com.delivery.order.model.OrderType;
import com.delivery.order.service.FoodPricing;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** The customer's food cart (one restaurant) with live prices, availability and the bill. */
public record FoodCartResponse(
        @Schema(description = "Always FOOD: food is checked out separately from the grocery cart")
        OrderType orderType,
        @Schema(description = "Restaurant of the dishes in the cart; null for an empty cart")
        Restaurant restaurant,
        List<Item> items,
        @Schema(description = "Total units of the available dishes")
        int itemCount,
        @Schema(description = "Bill of the available dishes")
        FoodPricing.Bill bill,
        boolean canCheckout,
        List<Issue> issues,
        @Schema(description = "The same issues with a customer-friendly message to display (e.g. \"Add dishes worth "
                + "₹40 more to place the order (minimum order ₹150).\")")
        List<IssueMessage> issueMessages) {

    public record IssueMessage(Issue code, String message) {
    }

    public record Restaurant(UUID id, String outletName, String logoUrl, boolean openNow, int avgPreparationMinutes) {
    }

    public record Item(
            @Schema(description = "Cart line id (use it to change the quantity or remove the line)")
            UUID cartItemId,
            UUID menuItemId,
            UUID variantId,
            String name,
            @Schema(example = "Full")
            String variantName,
            FoodType foodType,
            String imageUrl,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal lineTotal,
            boolean available) {
    }

    public enum Issue {
        EMPTY,
        RESTAURANT_CLOSED,
        ITEMS_UNAVAILABLE,
        MIN_ORDER_VALUE_NOT_MET
    }
}


