package com.delivery.dispatch.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.dispatch.dto.DeliverRequest;
import com.delivery.dispatch.dto.FoodDeliveryRequestResponse;
import com.delivery.dispatch.dto.RiderFoodDeliveryResponse;
import com.delivery.dispatch.service.RiderFoodDeliveryService;
import com.delivery.order.dto.ReasonRequest;
import com.delivery.user.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Food deliveries of the signed-in rider. Duty status, location and earnings are shared with grocery
 * ({@link RiderDeliveryController}); food orders are always picked up and delivered separately from grocery orders.
 */
@RestController
@RequestMapping("/v1/delivery-persons/me")
@RequiredArgsConstructor
@PreAuthorize("hasRole('DELIVERY_PERSON')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Rider food deliveries", description = "Accept, pick up and deliver food orders (never together with grocery orders)")
public class RiderFoodDeliveryController {

    private final RiderFoodDeliveryService deliveryService;

    @Operation(summary = "Food delivery requests near me",
            description = "Food orders accepted or ready at nearby restaurants that no rider has taken yet. Empty "
                    + "while carrying grocery orders.")
    @GetMapping("/food-delivery-requests")
    public List<FoodDeliveryRequestResponse> requests(@AuthenticationPrincipal Jwt jwt) {
        return deliveryService.requests(userId(jwt));
    }

    @Operation(summary = "Accept a food delivery request",
            description = "409 ORDER_TYPE_MISMATCH while carrying grocery orders; 409 ORDER_ALREADY_ASSIGNED when "
                    + "another rider took it first; 409 ACTIVE_DELIVERY_LIMIT_REACHED when already carrying the "
                    + "maximum number of food orders.")
    @PostMapping("/food-delivery-requests/{orderId}/accept")
    public RiderFoodDeliveryResponse accept(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return deliveryService.accept(userId(jwt), orderId);
    }

    @Operation(summary = "My food deliveries: active (default) or history (active=false), newest first")
    @GetMapping("/food-deliveries")
    public PageResponse<RiderFoodDeliveryResponse> deliveries(@AuthenticationPrincipal Jwt jwt,
                                                              @RequestParam(defaultValue = "true") boolean active,
                                                              @PageableDefault(size = 20) Pageable pageable) {
        return deliveryService.deliveries(userId(jwt), active, pageable);
    }

    @Operation(summary = "Food delivery details: pickup restaurant, customer address / phone, dishes, cash to collect")
    @GetMapping("/food-deliveries/{orderId}")
    public RiderFoodDeliveryResponse delivery(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return deliveryService.delivery(userId(jwt), orderId);
    }

    @Operation(summary = "Give a food delivery back before pickup")
    @PostMapping("/food-deliveries/{orderId}/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void release(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                        @Valid @RequestBody ReasonRequest request) {
        deliveryService.release(userId(jwt), orderId, request.reason().trim());
    }

    @Operation(summary = "Picked up from the restaurant (READY -> OUT_FOR_DELIVERY)",
            description = "409 ORDER_STATUS_CONFLICT while the restaurant is still preparing.")
    @PostMapping("/food-deliveries/{orderId}/pickup")
    public RiderFoodDeliveryResponse pickUp(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return deliveryService.pickUp(userId(jwt), orderId);
    }

    @Operation(summary = "Arrived at the customer's address")
    @PostMapping("/food-deliveries/{orderId}/arrived")
    public RiderFoodDeliveryResponse arrived(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return deliveryService.arrived(userId(jwt), orderId);
    }

    @Operation(summary = "Deliver with the customer's 4-digit OTP (OUT_FOR_DELIVERY -> DELIVERED)",
            description = "Cash on delivery: collect the cash and send cashCollected=true.")
    @PostMapping("/food-deliveries/{orderId}/deliver")
    public RiderFoodDeliveryResponse deliver(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                             @Valid @RequestBody DeliverRequest request) {
        return deliveryService.deliver(userId(jwt), orderId, request);
    }

    @Operation(summary = "Report a failed food delivery (customer unreachable / refused)")
    @PostMapping("/food-deliveries/{orderId}/fail")
    public RiderFoodDeliveryResponse fail(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                          @Valid @RequestBody ReasonRequest request) {
        return deliveryService.fail(userId(jwt), orderId, request.reason().trim());
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}


