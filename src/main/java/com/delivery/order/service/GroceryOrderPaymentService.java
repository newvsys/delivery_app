package com.delivery.order.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.notification.OrderNotificationPublisher;
import com.delivery.order.dto.GroceryOrderResponse;
import com.delivery.order.model.CancelledBy;
import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.GroceryOrderStatus;
import com.delivery.order.model.OrderPaymentStatus;
import com.delivery.order.model.PaymentMethod;
import com.delivery.order.repository.GroceryOrderRepository;
import com.delivery.payment.dto.PaymentFailureRequest;
import com.delivery.payment.dto.RazorpayCheckoutResponse;
import com.delivery.payment.dto.VerifyPaymentRequest;
import com.delivery.payment.gateway.PaymentGateway;
import com.delivery.payment.model.Payment;
import com.delivery.payment.model.PaymentStatus;
import com.delivery.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Razorpay payment flow of grocery orders:
 * <ol>
 *     <li>checkout returns the Razorpay checkout options ({@link #paymentCheckout} re-opens them for a retry);</li>
 *     <li>the app sends the checkout success response to {@link #verify} (signature check) - the order is PLACED;</li>
 *     <li>the Razorpay webhook ({@link RazorpayWebhookService} -> {@link #applyWebhookEvent}) confirms captures /
 *         failures even when the app never calls back;</li>
 *     <li>{@link #expireIfOverdue} cancels unpaid orders after the payment window (after a last check with
 *         Razorpay) and releases their stock.</li>
 * </ol>
 * Every step locks the order row, so callbacks, webhooks, cancellation and expiry never race. A capture for an
 * order that was cancelled meanwhile is refunded automatically.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GroceryOrderPaymentService {

    private final GroceryOrderService orderService;
    private final GroceryOrderRepository orderRepository;
    private final PaymentService paymentService;
    private final PaymentGateway gateway;
    private final OrderNotificationPublisher notifications;


    /** Razorpay checkout options for an unpaid online order (reuses the open Razorpay order). */
    @Transactional
    public RazorpayCheckoutResponse paymentCheckout(UUID userId, UUID orderId) {
        GroceryOrder order = orderService.lockOwnOrder(userId, orderId);
        if (order.getPaymentMethod() != PaymentMethod.ONLINE || order.getStatus() != GroceryOrderStatus.PAYMENT_PENDING
                || !order.getPaymentExpiresAt().isAfter(Instant.now())) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_PENDING);
        }
        return paymentService.openCheckout(order);
    }

    /** Verifies the checkout success response (HMAC signature) and confirms the order. Idempotent. */
    @Transactional
    public GroceryOrderResponse verify(UUID userId, UUID orderId, VerifyPaymentRequest request) {
        GroceryOrder order = orderService.lockOwnOrder(userId, orderId);
        Payment payment = paymentService.find(order, request.razorpayOrderId())
                .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_NOT_FOUND));
        if (!gateway.isValidPaymentSignature(request.razorpayOrderId(), request.razorpayPaymentId(),
                request.razorpaySignature())) {
            log.warn("Invalid Razorpay signature: orderId={} razorpayOrderId={}", orderId, request.razorpayOrderId());
            throw new ApiException(ErrorCode.INVALID_PAYMENT_SIGNATURE);
        }
        applyCapture(order, payment, request.razorpayPaymentId());
        return GroceryOrderResponse.from(order);
    }

    /** Stores a failed attempt reported by the app; the order stays payable until it expires. */
    @Transactional
    public GroceryOrderResponse reportFailure(UUID userId, UUID orderId, PaymentFailureRequest request) {
        GroceryOrder order = orderService.lockOwnOrder(userId, orderId);
        Payment payment = paymentService.find(order, request.razorpayOrderId())
                .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_NOT_FOUND));
        paymentService.recordFailure(payment, request.razorpayPaymentId(), request.code(), request.description());
        return GroceryOrderResponse.from(order);
    }

    /**
     * Applies a verified Razorpay webhook event (routed here by {@link RazorpayWebhookService}) to a grocery order:
     * confirms captures, records failed attempts.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void applyWebhookEvent(UUID orderId, RazorpayPaymentEvent event) {
        // lock the order first, then read the payment (fresh state under the lock)
        GroceryOrder order = orderRepository.findByIdForUpdate(orderId).orElseThrow();
        Payment payment = paymentService.find(order, event.razorpayOrderId()).orElseThrow();
        if (event.captured()) {
            if (event.amount() != PaymentService.toMinor(payment.getAmount())) {
                log.error("Razorpay webhook amount mismatch: razorpayOrderId={} expected={} got={}",
                        event.razorpayOrderId(), PaymentService.toMinor(payment.getAmount()), event.amount());
                return;
            }
            applyCapture(order, payment, event.razorpayPaymentId());
        } else {
            paymentService.recordFailure(payment, event.razorpayPaymentId(), event.errorCode(),
                    event.errorDescription());
        }
    }

    /**
     * Cancels an online order that was not paid in time (releasing its stock). Asks Razorpay first, so a capture
     * whose callback / webhook got lost still confirms the order. Gateway errors propagate (retried next run).
     */
    @Transactional
    public void expireIfOverdue(UUID orderId) {
        GroceryOrder order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null || order.getStatus() != GroceryOrderStatus.PAYMENT_PENDING
                || order.getPaymentExpiresAt().isAfter(Instant.now())) {
            return;
        }
        for (Payment payment : paymentService.paymentsOf(order)) {
            if (payment.getStatus().isOpen()) {
                Optional<String> capturedPaymentId = gateway.findCapturedPayment(payment.getProviderOrderId());
                if (capturedPaymentId.isPresent()) {
                    applyCapture(order, payment, capturedPaymentId.get());
                    return;
                }
            }
        }
        orderService.cancel(order, CancelledBy.SYSTEM, "Payment not completed in time");
    }

    /**
     * Applies a captured payment to the locked order: confirms an unpaid order, or refunds the money when the
     * order was cancelled / already paid meanwhile. Repeated notifications of the same capture are ignored.
     */
    private void applyCapture(GroceryOrder order, Payment payment, String razorpayPaymentId) {
        if (payment.getStatus() == PaymentStatus.PAID || payment.getStatus() == PaymentStatus.REFUNDED
                || payment.getStatus() == PaymentStatus.REFUND_FAILED) {
            return; // already processed
        }
        Instant now = Instant.now();
        paymentService.markPaid(payment, razorpayPaymentId, now);
        if (order.getStatus() == GroceryOrderStatus.PAYMENT_PENDING) {
            order.setStatus(GroceryOrderStatus.PLACED);
            order.setPaymentStatus(OrderPaymentStatus.PAID);
            order.setPaidAt(now);
            order.setPlacedAt(now);
            paymentService.cancelOpen(order);
            notifications.statusChanged(order);
            log.info("Grocery order paid and placed: orderId={} number={}", order.getId(), order.getOrderNumber());
        } else {
            log.warn("Payment captured for an order that is {} / {}; refunding: orderId={} razorpayPaymentId={}",
                    order.getStatus(), order.getPaymentStatus(), order.getId(), razorpayPaymentId);
            boolean refunded = paymentService.refund(payment, "Order " + order.getStatus().name().toLowerCase());
            if (order.getStatus() == GroceryOrderStatus.CANCELLED && order.getPaymentStatus() == OrderPaymentStatus.VOID) {
                order.setPaymentStatus(refunded ? OrderPaymentStatus.REFUNDED : OrderPaymentStatus.REFUND_PENDING);
            }
        }
        orderRepository.flush();
    }
}

