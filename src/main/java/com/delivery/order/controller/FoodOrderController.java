package com.delivery.order.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.order.dto.CancelOrderRequest;
import com.delivery.order.dto.CheckoutRequest;
import com.delivery.order.dto.FoodCheckoutResponse;
import com.delivery.order.dto.FoodOrderResponse;
import com.delivery.order.dto.FoodOrderSummaryResponse;
import com.delivery.order.dto.OrderTrackingResponse;
import com.delivery.order.model.FoodOrderStatus;
import com.delivery.order.service.FoodOrderPaymentService;
import com.delivery.order.service.FoodOrderService;
import com.delivery.order.service.OrderTrackingService;
import com.delivery.payment.dto.PaymentFailureRequest;
import com.delivery.payment.dto.RazorpayCheckoutResponse;
import com.delivery.payment.dto.VerifyPaymentRequest;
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

import java.util.UUID;

/** Food checkout, Razorpay payment, order history and cancellation for the signed-in customer. */
@RestController
@RequestMapping("/v1/customers/me/food-orders")
@RequiredArgsConstructor
@PreAuthorize("hasRole('CUSTOMER')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Food orders", description = "Food checkout, payment, history and cancellation (separate from grocery orders)")
public class FoodOrderController {

    private final FoodOrderService orderService;
    private final FoodOrderPaymentService paymentService;
    private final OrderTrackingService trackingService;

    @Operation(summary = "Place a food order for the food cart (checkout)",
            description = "Creates a food order only (the grocery cart is untouched) and empties the food cart. "
                    + "ONLINE: PAYMENT_PENDING with Razorpay checkout options; CASH_ON_DELIVERY: PLACED at once.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FoodCheckoutResponse checkout(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CheckoutRequest request) {
        return orderService.checkout(userId(jwt), request);
    }

    @Operation(summary = "Food order history (newest first)")
    @GetMapping
    public PageResponse<FoodOrderSummaryResponse> orders(@AuthenticationPrincipal Jwt jwt,
                                                         @RequestParam(required = false) FoodOrderStatus status,
                                                         @PageableDefault(size = 20) Pageable pageable) {
        return orderService.list(userId(jwt), status, pageable);
    }

    @Operation(summary = "Food order details")
    @GetMapping("/{orderId}")
    public FoodOrderResponse order(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return orderService.get(userId(jwt), orderId);
    }

    @Operation(summary = "Live tracking: rider position, restaurant, destination, phase and ETA",
            description = "Poll every pollAfterSeconds (10 s while the rider is on the way). The rider's location is "
                    + "shared only while the rider handles this order.")
    @GetMapping("/{orderId}/tracking")
    public OrderTrackingResponse tracking(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return trackingService.food(userId(jwt), orderId);
    }

    @Operation(summary = "Cancel a food order (until the restaurant accepts it)",
            description = "A paid amount is refunded to the original payment method via Razorpay.")
    @PostMapping("/{orderId}/cancel")
    public FoodOrderResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                    @Valid @RequestBody(required = false) CancelOrderRequest request) {
        return orderService.cancelByCustomer(userId(jwt), orderId, request == null ? null : request.reason());
    }

    @Operation(summary = "Razorpay checkout options to pay / retry paying an unpaid online food order")
    @PostMapping("/{orderId}/payment")
    public RazorpayCheckoutResponse payment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return paymentService.paymentCheckout(userId(jwt), orderId);
    }

    @Operation(summary = "Verify the Razorpay checkout success response and confirm the food order")
    @PostMapping("/{orderId}/payment/verify")
    public FoodOrderResponse verifyPayment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                           @Valid @RequestBody VerifyPaymentRequest request) {
        return paymentService.verify(userId(jwt), orderId, request);
    }

    @Operation(summary = "Report a failed payment attempt from the Razorpay checkout")
    @PostMapping("/{orderId}/payment/failure")
    public FoodOrderResponse paymentFailed(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                           @Valid @RequestBody PaymentFailureRequest request) {
        return paymentService.reportFailure(userId(jwt), orderId, request);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}


