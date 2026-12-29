package com.delivery.order.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.order.dto.AddCartItemRequest;
import com.delivery.order.dto.CartResponse;
import com.delivery.order.dto.UpdateCartItemRequest;
import com.delivery.order.service.GroceryCartService;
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

/** Grocery cart of the signed-in customer. Every call returns the whole cart with live prices and the bill. */
@RestController
@RequestMapping("/v1/customers/me/grocery-cart")
@RequiredArgsConstructor
@PreAuthorize("hasRole('CUSTOMER')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Grocery cart", description = "Instant grocery cart of the signed-in customer (one store per cart)")
public class GroceryCartController {

    private final GroceryCartService cartService;

    @Operation(summary = "Get the cart with availability, bill and checkout readiness")
    @GetMapping
    public CartResponse cart(@AuthenticationPrincipal Jwt jwt) {
        return cartService.getCart(userId(jwt));
    }

    @Operation(summary = "Add a product (adds to the quantity already in the cart)",
            description = "409 CART_STORE_MISMATCH when the cart holds another store's products (send replaceCart=true "
                    + "to start a new cart); 409 INSUFFICIENT_STOCK above the available / per-order quantity.")
    @PostMapping("/items")
    public CartResponse addItem(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AddCartItemRequest request) {
        return cartService.addItem(userId(jwt), request);
    }

    @Operation(summary = "Set the quantity of a product in the cart (0 removes it)")
    @PutMapping("/items/{productId}")
    public CartResponse updateItem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID productId,
                                   @Valid @RequestBody UpdateCartItemRequest request) {
        return cartService.updateItem(userId(jwt), productId, request.quantity());
    }

    @Operation(summary = "Remove a product from the cart")
    @DeleteMapping("/items/{productId}")
    public CartResponse removeItem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID productId) {
        return cartService.removeItem(userId(jwt), productId);
    }

    @Operation(summary = "Empty the cart")
    @DeleteMapping
    public CartResponse clear(@AuthenticationPrincipal Jwt jwt) {
        return cartService.clear(userId(jwt));
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

