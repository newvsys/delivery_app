package com.delivery.order.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.order.dto.CancelOrderRequest;
import com.delivery.order.dto.CheckoutRequest;
import com.delivery.order.dto.CheckoutResponse;
import com.delivery.order.dto.GroceryOrderResponse;
import com.delivery.order.dto.GroceryOrderSummaryResponse;
import com.delivery.order.dto.OrderTrackingResponse;
import com.delivery.order.model.GroceryOrderStatus;
import com.delivery.order.service.GroceryOrderPaymentService;
import com.delivery.order.service.GroceryOrderService;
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

/** Checkout, Razorpay payment, order history and cancellation for the signed-in customer. */
@RestController
@RequestMapping("/v1/customers/me/grocery-orders")
@RequiredArgsConstructor
@PreAuthorize("hasRole('CUSTOMER')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Grocery orders", description = "Checkout, Razorpay payment, order history and cancellation")
public class GroceryOrderController {

    private final GroceryOrderService orderService;
    private final GroceryOrderPaymentService paymentService;
    private final OrderTrackingService trackingService;

    @Operation(summary = "Place an order for the cart (checkout)",
            description = "Reserves the stock and empties the cart. ONLINE: the order is PAYMENT_PENDING and the "
                    + "response contains the Razorpay checkout options - open the checkout and send its success "
                    + "response to POST /{orderId}/payment/verify. CASH_ON_DELIVERY: the order is PLACED at once.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CheckoutResponse checkout(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CheckoutRequest request) {
        return orderService.checkout(userId(jwt), request);
    }

    @Operation(summary = "Order history (newest first)")
    @GetMapping
    public PageResponse<GroceryOrderSummaryResponse> orders(@AuthenticationPrincipal Jwt jwt,
                                                            @RequestParam(required = false) GroceryOrderStatus status,
                                                            @PageableDefault(size = 20) Pageable pageable) {
        return orderService.list(userId(jwt), status, pageable);
    }

    @Operation(summary = "Order details")
    @GetMapping("/{orderId}")
    public GroceryOrderResponse order(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return orderService.get(userId(jwt), orderId);
    }

    @Operation(summary = "Live tracking: rider position, store, destination, phase and ETA",
            description = "Poll every pollAfterSeconds (10 s while the rider is on the way). The rider's location is "
                    + "shared only while the rider handles this order.")
    @GetMapping("/{orderId}/tracking")
    public OrderTrackingResponse tracking(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return trackingService.grocery(userId(jwt), orderId);
    }

    @Operation(summary = "Cancel an order (until the store accepts it)",
            description = "Releases the stock; a paid amount is refunded to the original payment method via Razorpay.")
    @PostMapping("/{orderId}/cancel")
    public GroceryOrderResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                       @Valid @RequestBody(required = false) CancelOrderRequest request) {
        return orderService.cancelByCustomer(userId(jwt), orderId, request == null ? null : request.reason());
    }

    @Operation(summary = "Razorpay checkout options to pay / retry paying an unpaid online order",
            description = "409 PAYMENT_NOT_PENDING when the order is paid, cancelled, cash on delivery or expired.")
    @PostMapping("/{orderId}/payment")
    public RazorpayCheckoutResponse payment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return paymentService.paymentCheckout(userId(jwt), orderId);
    }

    @Operation(summary = "Verify the Razorpay checkout success response and confirm the order",
            description = "Send razorpay_order_id, razorpay_payment_id and razorpay_signature from the checkout handler. "
                    + "Idempotent; 400 INVALID_PAYMENT_SIGNATURE when the signature does not match.")
    @PostMapping("/{orderId}/payment/verify")
    public GroceryOrderResponse verifyPayment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                              @Valid @RequestBody VerifyPaymentRequest request) {
        return paymentService.verify(userId(jwt), orderId, request);
    }

    @Operation(summary = "Report a failed payment attempt from the Razorpay checkout",
            description = "Recorded for history / support; the order stays payable until it expires.")
    @PostMapping("/{orderId}/payment/failure")
    public GroceryOrderResponse paymentFailed(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId,
                                              @Valid @RequestBody PaymentFailureRequest request) {
        return paymentService.reportFailure(userId(jwt), orderId, request);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

