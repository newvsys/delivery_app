package com.delivery.order.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.order.dto.AdminOrderFilter;
import com.delivery.order.dto.AdminOrderStatsResponse;
import com.delivery.order.dto.AdminOrderSummaryResponse;
import com.delivery.order.dto.FoodOrderResponse;
import com.delivery.order.dto.GroceryOrderResponse;
import com.delivery.order.dto.ReasonRequest;
import com.delivery.order.model.FoodOrderStatus;
import com.delivery.order.model.GroceryOrderStatus;
import com.delivery.order.model.OrderPaymentStatus;
import com.delivery.order.model.PaymentMethod;
import com.delivery.order.service.AdminOrderService;
import com.delivery.user.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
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

import java.time.Instant;
import java.util.UUID;

/**
 * Admin / support operations on all grocery and food orders: search, details, dashboard counts, cancellation,
 * failed delivery, unassigning a rider and re-sending the order e-mails (customer + admins).
 */
@RestController
@RequestMapping("/v1/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Admin - Orders", description = "Search and manage all grocery and food orders")
public class AdminOrderController {

    private final AdminOrderService adminOrderService;

    @Operation(summary = "Order counts per status (grocery and food)")
    @GetMapping("/orders/stats")
    public AdminOrderStatsResponse stats() {
        return adminOrderService.stats();
    }

    // ---------------------------------------------------------------- grocery

    @Operation(summary = "Search grocery orders (newest first)")
    @GetMapping("/grocery-orders")
    public PageResponse<AdminOrderSummaryResponse> groceryOrders(
            @RequestParam(required = false) GroceryOrderStatus status,
            @RequestParam(required = false) PaymentMethod paymentMethod,
            @RequestParam(required = false) OrderPaymentStatus paymentStatus,
            @Parameter(description = "Fulfilment center id") @RequestParam(required = false) UUID centerId,
            @RequestParam(required = false) UUID deliveryPersonId,
            @RequestParam(required = false) String orderNumber,
            @Parameter(description = "Customer delivery phone (E.164)") @RequestParam(required = false) String phone,
            @Parameter(description = "Created at or after (ISO-8601)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @Parameter(description = "Created before (ISO-8601)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return adminOrderService.listGrocery(status, new AdminOrderFilter(paymentMethod, paymentStatus, centerId,
                deliveryPersonId, orderNumber, phone, from, to), pageable);
    }

    @Operation(summary = "Grocery order details")
    @GetMapping("/grocery-orders/{orderId}")
    public GroceryOrderResponse groceryOrder(@PathVariable UUID orderId) {
        return adminOrderService.getGrocery(orderId);
    }

    @Operation(summary = "Cancel a grocery order before pickup",
            description = "Releases the stock, voids / refunds the payment, frees the rider and e-mails the customer and admins.")
    @PostMapping("/grocery-orders/{orderId}/cancel")
    public GroceryOrderResponse cancelGrocery(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                              @Valid @RequestBody ReasonRequest request) {
        return adminOrderService.cancelGrocery(adminId(jwt), orderId, request.reason().trim());
    }

    @Operation(summary = "Mark a picked-up grocery order as not delivered (OUT_FOR_DELIVERY -> DELIVERY_FAILED)",
            description = "Refunds an online payment and frees the rider.")
    @PostMapping("/grocery-orders/{orderId}/fail-delivery")
    public GroceryOrderResponse failGroceryDelivery(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                                    @Valid @RequestBody ReasonRequest request) {
        return adminOrderService.failGroceryDelivery(adminId(jwt), orderId, request.reason().trim());
    }

    @Operation(summary = "Remove the assigned rider before pickup so another rider can take the delivery")
    @PostMapping("/grocery-orders/{orderId}/unassign-rider")
    public GroceryOrderResponse unassignGroceryRider(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return adminOrderService.unassignGroceryRider(adminId(jwt), orderId);
    }

    @Operation(summary = "Re-send the order status / delivery confirmation e-mail (customer + admins)")
    @PostMapping("/grocery-orders/{orderId}/notifications/resend")
    public ResponseEntity<Void> resendGroceryNotification(@PathVariable UUID orderId) {
        adminOrderService.resendGroceryNotification(orderId);
        return ResponseEntity.accepted().build();
    }

    // ---------------------------------------------------------------- food

    @Operation(summary = "Search food orders (newest first)")
    @GetMapping("/food-orders")
    public PageResponse<AdminOrderSummaryResponse> foodOrders(
            @RequestParam(required = false) FoodOrderStatus status,
            @RequestParam(required = false) PaymentMethod paymentMethod,
            @RequestParam(required = false) OrderPaymentStatus paymentStatus,
            @Parameter(description = "Food vendor id") @RequestParam(required = false) UUID vendorId,
            @RequestParam(required = false) UUID deliveryPersonId,
            @RequestParam(required = false) String orderNumber,
            @Parameter(description = "Customer delivery phone (E.164)") @RequestParam(required = false) String phone,
            @Parameter(description = "Created at or after (ISO-8601)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @Parameter(description = "Created before (ISO-8601)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return adminOrderService.listFood(status, new AdminOrderFilter(paymentMethod, paymentStatus, vendorId,
                deliveryPersonId, orderNumber, phone, from, to), pageable);
    }

    @Operation(summary = "Food order details")
    @GetMapping("/food-orders/{orderId}")
    public FoodOrderResponse foodOrder(@PathVariable UUID orderId) {
        return adminOrderService.getFood(orderId);
    }

    @Operation(summary = "Cancel a food order before pickup",
            description = "Voids / refunds the payment, frees the rider and e-mails the customer and admins.")
    @PostMapping("/food-orders/{orderId}/cancel")
    public FoodOrderResponse cancelFood(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                        @Valid @RequestBody ReasonRequest request) {
        return adminOrderService.cancelFood(adminId(jwt), orderId, request.reason().trim());
    }

    @Operation(summary = "Mark a picked-up food order as not delivered (OUT_FOR_DELIVERY -> DELIVERY_FAILED)",
            description = "Refunds an online payment and frees the rider.")
    @PostMapping("/food-orders/{orderId}/fail-delivery")
    public FoodOrderResponse failFoodDelivery(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                              @Valid @RequestBody ReasonRequest request) {
        return adminOrderService.failFoodDelivery(adminId(jwt), orderId, request.reason().trim());
    }

    @Operation(summary = "Remove the assigned rider before pickup so another rider can take the delivery")
    @PostMapping("/food-orders/{orderId}/unassign-rider")
    public FoodOrderResponse unassignFoodRider(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return adminOrderService.unassignFoodRider(adminId(jwt), orderId);
    }

    @Operation(summary = "Re-send the order status / delivery confirmation e-mail (customer + admins)")
    @PostMapping("/food-orders/{orderId}/notifications/resend")
    public ResponseEntity<Void> resendFoodNotification(@PathVariable UUID orderId) {
        adminOrderService.resendFoodNotification(orderId);
        return ResponseEntity.accepted().build();
    }

    private static UUID adminId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

