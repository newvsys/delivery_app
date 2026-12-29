package com.delivery.order.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.notification.OrderNotificationPublisher;
import com.delivery.order.dto.FoodOrderResponse;
import com.delivery.order.model.CancelledBy;
import com.delivery.order.model.FoodOrder;
import com.delivery.order.model.FoodOrderStatus;
import com.delivery.order.model.OrderPaymentStatus;
import com.delivery.order.model.PaymentMethod;
import com.delivery.order.repository.FoodOrderRepository;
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
 * Razorpay payment flow of food orders (same steps as grocery, on food orders only): checkout options / retry,
 * signature verification, webhook events and expiry of unpaid orders. Every step locks the order row.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FoodOrderPaymentService {

    private final FoodOrderService orderService;
    private final FoodOrderRepository orderRepository;
    private final PaymentService paymentService;
    private final PaymentGateway gateway;
    private final OrderNotificationPublisher notifications;


    /** Razorpay checkout options for an unpaid online order (reuses the open Razorpay order). */
    @Transactional
    public RazorpayCheckoutResponse paymentCheckout(UUID userId, UUID orderId) {
        FoodOrder order = orderService.lockOwnOrder(userId, orderId);
        if (order.getPaymentMethod() != PaymentMethod.ONLINE || order.getStatus() != FoodOrderStatus.PAYMENT_PENDING
                || !order.getPaymentExpiresAt().isAfter(Instant.now())) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_PENDING);
        }
        return paymentService.openCheckout(order);
    }

    /** Verifies the checkout success response (HMAC signature) and confirms the order. Idempotent. */
    @Transactional
    public FoodOrderResponse verify(UUID userId, UUID orderId, VerifyPaymentRequest request) {
        FoodOrder order = orderService.lockOwnOrder(userId, orderId);
        Payment payment = paymentService.find(order, request.razorpayOrderId())
                .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_NOT_FOUND));
        if (!gateway.isValidPaymentSignature(request.razorpayOrderId(), request.razorpayPaymentId(),
                request.razorpaySignature())) {
            log.warn("Invalid Razorpay signature: foodOrderId={} razorpayOrderId={}", orderId, request.razorpayOrderId());
            throw new ApiException(ErrorCode.INVALID_PAYMENT_SIGNATURE);
        }
        applyCapture(order, payment, request.razorpayPaymentId());
        return FoodOrderResponse.from(order);
    }

    /** Stores a failed attempt reported by the app; the order stays payable until it expires. */
    @Transactional
    public FoodOrderResponse reportFailure(UUID userId, UUID orderId, PaymentFailureRequest request) {
        FoodOrder order = orderService.lockOwnOrder(userId, orderId);
        Payment payment = paymentService.find(order, request.razorpayOrderId())
                .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_NOT_FOUND));
        paymentService.recordFailure(payment, request.razorpayPaymentId(), request.code(), request.description());
        return FoodOrderResponse.from(order);
    }

    /** Applies a verified Razorpay webhook event (routed by {@link RazorpayWebhookService}) to a food order. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void applyWebhookEvent(UUID orderId, RazorpayPaymentEvent event) {
        FoodOrder order = orderRepository.findByIdForUpdate(orderId).orElseThrow();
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

    /** Cancels an online order that was not paid in time (after a last check with Razorpay). */
    @Transactional
    public void expireIfOverdue(UUID orderId) {
        FoodOrder order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null || order.getStatus() != FoodOrderStatus.PAYMENT_PENDING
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

    /** Confirms an unpaid order, or refunds the money when the order was cancelled / already paid meanwhile. */
    private void applyCapture(FoodOrder order, Payment payment, String razorpayPaymentId) {
        if (payment.getStatus() == PaymentStatus.PAID || payment.getStatus() == PaymentStatus.REFUNDED
                || payment.getStatus() == PaymentStatus.REFUND_FAILED) {
            return; // already processed
        }
        Instant now = Instant.now();
        paymentService.markPaid(payment, razorpayPaymentId, now);
        if (order.getStatus() == FoodOrderStatus.PAYMENT_PENDING) {
            order.setStatus(FoodOrderStatus.PLACED);
            order.setPaymentStatus(OrderPaymentStatus.PAID);
            order.setPaidAt(now);
            order.setPlacedAt(now);
            paymentService.cancelOpen(order);
            notifications.statusChanged(order);
            log.info("Food order paid and placed: orderId={} number={}", order.getId(), order.getOrderNumber());
        } else {
            log.warn("Payment captured for a food order that is {} / {}; refunding: orderId={} razorpayPaymentId={}",
                    order.getStatus(), order.getPaymentStatus(), order.getId(), razorpayPaymentId);
            boolean refunded = paymentService.refund(payment, "Order " + order.getStatus().name().toLowerCase());
            if (order.getStatus() == FoodOrderStatus.CANCELLED && order.getPaymentStatus() == OrderPaymentStatus.VOID) {
                order.setPaymentStatus(refunded ? OrderPaymentStatus.REFUNDED : OrderPaymentStatus.REFUND_PENDING);
            }
        }
        orderRepository.flush();
    }
}


