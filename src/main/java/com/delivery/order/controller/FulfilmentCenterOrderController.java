package com.delivery.order.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.order.dto.GroceryOrderResponse;
import com.delivery.order.dto.GroceryOrderSummaryResponse;
import com.delivery.order.dto.ReasonRequest;
import com.delivery.order.model.GroceryOrderStatus;
import com.delivery.order.service.FulfilmentCenterOrderService;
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

/** Order queue of the signed-in fulfilment center: accept, pack (ready for pickup) or cancel. */
@RestController
@RequestMapping("/v1/fulfilment-centers/me/orders")
@RequiredArgsConstructor
@PreAuthorize("hasRole('FULFILMENT_CENTER')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Fulfilment center orders", description = "Order queue of the signed-in fulfilment center")
public class FulfilmentCenterOrderController {

    private final FulfilmentCenterOrderService orderService;

    @Operation(summary = "Orders of the store (newest first), optionally by status, e.g. PLACED for new orders")
    @GetMapping
    public PageResponse<GroceryOrderSummaryResponse> orders(@AuthenticationPrincipal Jwt jwt,
                                                            @RequestParam(required = false) GroceryOrderStatus status,
                                                            @PageableDefault(size = 20) Pageable pageable) {
        return orderService.list(userId(jwt), status, pageable);
    }

    @Operation(summary = "Order details (items to pick, customer, assigned rider)")
    @GetMapping("/{orderId}")
    public GroceryOrderResponse order(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return orderService.get(userId(jwt), orderId);
    }

    @Operation(summary = "Accept a new order (PLACED -> ACCEPTED); riders can now take the delivery")
    @PostMapping("/{orderId}/accept")
    public GroceryOrderResponse accept(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return orderService.accept(userId(jwt), orderId);
    }

    @Operation(summary = "Mark the order packed and ready for pickup (ACCEPTED -> PACKED)")
    @PostMapping("/{orderId}/packed")
    public GroceryOrderResponse packed(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return orderService.markPacked(userId(jwt), orderId);
    }

    @Operation(summary = "Cancel an order before pickup",
            description = "Releases the stock and refunds an online payment; the assigned rider is freed.")
    @PostMapping("/{orderId}/cancel")
    public GroceryOrderResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                       @Valid @RequestBody ReasonRequest request) {
        return orderService.cancel(userId(jwt), orderId, request.reason().trim());
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

