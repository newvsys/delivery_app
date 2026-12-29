package com.delivery.order.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.order.dto.AcceptFoodOrderRequest;
import com.delivery.order.dto.FoodOrderResponse;
import com.delivery.order.dto.FoodOrderSummaryResponse;
import com.delivery.order.dto.ReasonRequest;
import com.delivery.order.model.FoodOrderStatus;
import com.delivery.order.service.FoodVendorOrderService;
import com.delivery.user.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Order queue of the signed-in food vendor: accept, mark ready for pickup or cancel. */
@RestController
@RequestMapping("/v1/food-vendors/me/orders")
@RequiredArgsConstructor
@PreAuthorize("hasRole('FOOD_VENDOR')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Food vendor orders", description = "Order queue of the signed-in restaurant")
public class FoodVendorOrderController {

    private final FoodVendorOrderService orderService;

    @Operation(summary = "Orders of the restaurant (newest first), optionally by status, e.g. PLACED for new orders")
    @GetMapping
    public PageResponse<FoodOrderSummaryResponse> orders(@AuthenticationPrincipal Jwt jwt,
                                                         @RequestParam(required = false) FoodOrderStatus status,
                                                         @PageableDefault(size = 20) Pageable pageable) {
        return orderService.list(userId(jwt), status, pageable);
    }

    @Operation(summary = "Order details (dishes to prepare, assigned rider)")
    @GetMapping("/{orderId}")
    public FoodOrderResponse order(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return orderService.get(userId(jwt), orderId);
    }

    @Operation(summary = "Accept a new order and start preparing (PLACED -> ACCEPTED); riders can now take it")
    @PostMapping("/{orderId}/accept")
    public FoodOrderResponse accept(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                    @Valid @RequestBody(required = false) AcceptFoodOrderRequest request) {
        return orderService.accept(userId(jwt), orderId, request == null ? null : request.preparationMinutes());
    }

    @Operation(summary = "Food packed and ready for pickup (ACCEPTED -> READY)")
    @PostMapping("/{orderId}/ready")
    public FoodOrderResponse ready(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return orderService.markReady(userId(jwt), orderId);
    }

    @Operation(summary = "Cancel an order before pickup",
            description = "Refunds an online payment; the assigned rider is freed.")
    @PostMapping("/{orderId}/cancel")
    public FoodOrderResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                    @Valid @RequestBody ReasonRequest request) {
        return orderService.cancel(userId(jwt), orderId, request.reason().trim());
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}


