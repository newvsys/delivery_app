package com.delivery.order.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.order.dto.AddFoodCartItemRequest;
import com.delivery.order.dto.FoodCartResponse;
import com.delivery.order.dto.UpdateCartItemRequest;
import com.delivery.order.service.FoodCartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Food cart of the signed-in customer (one restaurant per cart, separate from the grocery cart). */
@RestController
@RequestMapping("/v1/customers/me/food-cart")
@RequiredArgsConstructor
@PreAuthorize("hasRole('CUSTOMER')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Food cart", description = "Food cart of the signed-in customer (one restaurant per cart; never mixed with groceries)")
public class FoodCartController {

    private final FoodCartService cartService;

    @Operation(summary = "Get the food cart with availability, bill and checkout readiness")
    @GetMapping
    public FoodCartResponse cart(@AuthenticationPrincipal Jwt jwt) {
        return cartService.getCart(userId(jwt));
    }

    @Operation(summary = "Add a dish (adds to the quantity already in the cart)",
            description = "409 CART_VENDOR_MISMATCH when the cart holds another restaurant's dishes (send "
                    + "replaceCart=true to start a new cart); 409 CART_ITEMS_UNAVAILABLE when out of stock.")
    @PostMapping("/items")
    public FoodCartResponse addItem(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AddFoodCartItemRequest request) {
        return cartService.addItem(userId(jwt), request);
    }

    @Operation(summary = "Set the quantity of a cart line (0 removes it)")
    @PutMapping("/items/{cartItemId}")
    public FoodCartResponse updateItem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID cartItemId,
                                       @Valid @RequestBody UpdateCartItemRequest request) {
        return cartService.updateItem(userId(jwt), cartItemId, request.quantity());
    }

    @Operation(summary = "Remove a cart line")
    @DeleteMapping("/items/{cartItemId}")
    public FoodCartResponse removeItem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID cartItemId) {
        return cartService.removeItem(userId(jwt), cartItemId);
    }

    @Operation(summary = "Empty the food cart")
    @DeleteMapping
    public FoodCartResponse clear(@AuthenticationPrincipal Jwt jwt) {
        return cartService.clear(userId(jwt));
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}


