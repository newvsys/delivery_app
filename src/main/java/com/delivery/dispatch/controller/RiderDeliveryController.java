package com.delivery.dispatch.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.dispatch.dto.AvailabilityRequest;
import com.delivery.dispatch.dto.DeliverRequest;
import com.delivery.dispatch.dto.DeliveryRequestResponse;
import com.delivery.dispatch.dto.EarningsResponse;
import com.delivery.dispatch.dto.LocationRequest;
import com.delivery.dispatch.dto.RiderDeliveryResponse;
import com.delivery.dispatch.dto.RiderStatusResponse;
import com.delivery.dispatch.service.RiderDeliveryService;
import com.delivery.order.dto.ReasonRequest;
import com.delivery.user.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Delivery operations of the signed-in rider: duty status, delivery requests, pickup, delivery, earnings. */
@RestController
@RequestMapping("/v1/delivery-persons/me")
@RequiredArgsConstructor
@PreAuthorize("hasRole('DELIVERY_PERSON')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Rider deliveries", description = "Go online, accept, pick up and deliver grocery orders")
public class RiderDeliveryController {

    private final RiderDeliveryService deliveryService;

    // ---------------------------------------------------------------- duty

    @Operation(summary = "Duty status (ONLINE / OFFLINE / BUSY), location and active delivery count")
    @GetMapping("/duty")
    public RiderStatusResponse duty(@AuthenticationPrincipal Jwt jwt) {
        return deliveryService.status(userId(jwt));
    }

    @Operation(summary = "Go online / offline",
            description = "ONLINE needs an approved (ACTIVE) account and a location (send it here or via PUT "
                    + "/location). OFFLINE is refused (409 HAS_ACTIVE_DELIVERIES) while carrying orders.")
    @PutMapping("/duty")
    public RiderStatusResponse setDuty(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AvailabilityRequest request) {
        return deliveryService.setAvailability(userId(jwt), request);
    }

    @Operation(summary = "Share the current GPS location (every few seconds while online)",
            description = "Used for nearby delivery requests and shown to customers for live tracking.")
    @PutMapping("/location")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void location(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody LocationRequest request) {
        deliveryService.updateLocation(userId(jwt), request);
    }

    // ---------------------------------------------------------------- requests

    @Operation(summary = "Delivery requests near me",
            description = "Orders accepted or packed by nearby stores that no rider has taken yet, closest store "
                    + "first, with the payout and cash to collect. Requires being ONLINE / BUSY with a location.")
    @GetMapping("/delivery-requests")
    public List<DeliveryRequestResponse> requests(@AuthenticationPrincipal Jwt jwt) {
        return deliveryService.requests(userId(jwt));
    }

    @Operation(summary = "Accept a delivery request",
            description = "409 ORDER_ALREADY_ASSIGNED when another rider took it first; 409 "
                    + "ACTIVE_DELIVERY_LIMIT_REACHED when carrying the maximum number of orders.")
    @PostMapping("/delivery-requests/{orderId}/accept")
    public RiderDeliveryResponse accept(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return deliveryService.accept(userId(jwt), orderId);
    }

    // ---------------------------------------------------------------- my deliveries

    @Operation(summary = "My deliveries: active (default) or history (active=false), newest first")
    @GetMapping("/deliveries")
    public PageResponse<RiderDeliveryResponse> deliveries(@AuthenticationPrincipal Jwt jwt,
                                                          @RequestParam(defaultValue = "true") boolean active,
                                                          @PageableDefault(size = 20) Pageable pageable) {
        return deliveryService.deliveries(userId(jwt), active, pageable);
    }

    @Operation(summary = "Delivery details: pickup store, customer address / phone, items, cash to collect")
    @GetMapping("/deliveries/{orderId}")
    public RiderDeliveryResponse delivery(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return deliveryService.delivery(userId(jwt), orderId);
    }

    @Operation(summary = "Give a delivery back before pickup (another rider can take it)")
    @PostMapping("/deliveries/{orderId}/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void release(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                        @Valid @RequestBody ReasonRequest request) {
        deliveryService.release(userId(jwt), orderId, request.reason().trim());
    }

    @Operation(summary = "Picked up from the store (PACKED -> OUT_FOR_DELIVERY)",
            description = "409 ORDER_STATUS_CONFLICT while the store is still packing.")
    @PostMapping("/deliveries/{orderId}/pickup")
    public RiderDeliveryResponse pickUp(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return deliveryService.pickUp(userId(jwt), orderId);
    }

    @Operation(summary = "Arrived at the customer's address")
    @PostMapping("/deliveries/{orderId}/arrived")
    public RiderDeliveryResponse arrived(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return deliveryService.arrived(userId(jwt), orderId);
    }

    @Operation(summary = "Deliver with the customer's 4-digit OTP (OUT_FOR_DELIVERY -> DELIVERED)",
            description = "Cash on delivery: collect the cash and send cashCollected=true. 400 INVALID_DELIVERY_OTP "
                    + "for a wrong code; after 5 wrong codes 429 OTP_LIMIT_EXCEEDED.")
    @PostMapping("/deliveries/{orderId}/deliver")
    public RiderDeliveryResponse deliver(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                         @Valid @RequestBody DeliverRequest request) {
        return deliveryService.deliver(userId(jwt), orderId, request);
    }

    @Operation(summary = "Report a failed delivery (customer unreachable / refused)",
            description = "Order becomes DELIVERY_FAILED; return the bag to the store. Online payments are refunded.")
    @PostMapping("/deliveries/{orderId}/fail")
    public RiderDeliveryResponse fail(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                      @Valid @RequestBody ReasonRequest request) {
        return deliveryService.fail(userId(jwt), orderId, request.reason().trim());
    }

    // ---------------------------------------------------------------- earnings

    @Operation(summary = "Earnings: delivered orders, fees and COD cash collected (dates inclusive, IST)",
            description = "Defaults to today.")
    @GetMapping("/earnings")
    public EarningsResponse earnings(@AuthenticationPrincipal Jwt jwt,
                                     @Parameter(example = "2026-12-01")
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                                     LocalDate from,
                                     @Parameter(example = "2026-12-23")
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                                     LocalDate to) {
        return deliveryService.earnings(userId(jwt), from, to);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

