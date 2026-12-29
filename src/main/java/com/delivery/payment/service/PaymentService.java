package com.delivery.payment.service;

import com.delivery.common.exception.ApiException;
import com.delivery.config.RazorpayProperties;
import com.delivery.order.model.OrderType;
import com.delivery.order.model.PayableOrder;
import com.delivery.payment.dto.RazorpayCheckoutResponse;
import com.delivery.payment.gateway.PaymentGateway;
import com.delivery.payment.model.Payment;
import com.delivery.payment.model.PaymentStatus;
import com.delivery.payment.repository.PaymentRepository;
import com.delivery.user.model.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Razorpay payment records of grocery and food orders: creating Razorpay orders for the checkout, recording
 * outcomes and refunds. Each payment belongs to exactly one order of one type. Callers hold the row lock of the
 * order (all methods need a running transaction).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentGateway gateway;
    private final RazorpayProperties properties;

    /** Checkout options for the order: reuses an open Razorpay order of the same amount or creates a new one. */
    public RazorpayCheckoutResponse openCheckout(PayableOrder order) {
        Payment payment = paymentsOf(order).stream()
                .filter(p -> p.getStatus().isOpen() && p.getAmount().compareTo(order.getTotalAmount()) == 0)
                .findFirst()
                .orElseGet(() -> create(order));
        User user = order.getCustomer().getUser();
        return new RazorpayCheckoutResponse(gateway.keyId(), payment.getProviderOrderId(), toMinor(payment.getAmount()),
                payment.getCurrency(), properties.merchantName(), "Order " + order.getOrderNumber(),
                new RazorpayCheckoutResponse.Prefill(user.getFullName(), user.getEmail(), user.getPhone()),
                order.getPaymentExpiresAt());
    }

    public List<Payment> paymentsOf(PayableOrder order) {
        return order.getOrderType() == OrderType.FOOD
                ? paymentRepository.findByFoodOrderIdOrderByCreatedAtDesc(order.getId())
                : paymentRepository.findByOrderIdOrderByCreatedAtDesc(order.getId());
    }

    /** The payment of this order with the given Razorpay order id (never another order's or another type's). */
    public Optional<Payment> find(PayableOrder order, String providerOrderId) {
        return paymentRepository.findByProviderOrderId(providerOrderId).filter(p -> belongsTo(p, order));
    }

    public void markPaid(Payment payment, String providerPaymentId, Instant now) {
        payment.setStatus(PaymentStatus.PAID);
        payment.setProviderPaymentId(providerPaymentId);
        payment.setPaidAt(now);
        log.info("Payment captured: orderType={} orderId={} razorpayOrderId={} razorpayPaymentId={}",
                payment.payableOrder().getOrderType(), payment.payableOrder().getId(), payment.getProviderOrderId(),
                providerPaymentId);
    }

    /** Records a failed attempt; the customer can retry with the same Razorpay order. */
    public void recordFailure(Payment payment, String providerPaymentId, String code, String reason) {
        if (!payment.getStatus().isOpen()) {
            return;
        }
        payment.setStatus(PaymentStatus.FAILED);
        if (providerPaymentId != null && !providerPaymentId.isBlank()) {
            payment.setProviderPaymentId(providerPaymentId);
        }
        payment.setFailureCode(truncate(code, 100));
        payment.setFailureReason(truncate(reason, 500));
        log.info("Payment attempt failed: orderId={} razorpayOrderId={} code={}", payment.payableOrder().getId(),
                payment.getProviderOrderId(), code);
    }

    /** Cancels the open (unpaid) Razorpay orders of an order. */
    public void cancelOpen(PayableOrder order) {
        paymentsOf(order).stream().filter(p -> p.getStatus().isOpen())
                .forEach(p -> p.setStatus(PaymentStatus.CANCELLED));
    }

    /**
     * Refunds a captured payment in full. Returns false (status REFUND_FAILED, for manual follow-up) when Razorpay
     * rejects or cannot be reached, so the cancellation itself still goes through.
     */
    public boolean refund(Payment payment, String reason) {
        PayableOrder order = payment.payableOrder();
        try {
            String refundId = gateway.refund(payment.getProviderPaymentId(), toMinor(payment.getAmount()),
                    Map.of("order_number", order.getOrderNumber(), "reason", truncate(reason, 200)));
            payment.setStatus(PaymentStatus.REFUNDED);
            payment.setRefundId(refundId);
            payment.setRefundedAt(Instant.now());
            return true;
        } catch (ApiException e) {
            payment.setStatus(PaymentStatus.REFUND_FAILED);
            log.error("Refund needs manual follow-up: orderType={} orderId={} razorpayPaymentId={}",
                    order.getOrderType(), order.getId(), payment.getProviderPaymentId());
            return false;
        }
    }

    private Payment create(PayableOrder order) {
        PaymentGateway.GatewayOrder gatewayOrder = gateway.createOrder(toMinor(order.getTotalAmount()),
                properties.currency(), order.getOrderNumber(),
                Map.of("order_id", order.getId().toString(), "order_number", order.getOrderNumber(),
                        "order_type", order.getOrderType().name()));
        Payment payment = new Payment();
        payment.setPayableOrder(order);
        payment.setProviderOrderId(gatewayOrder.id());
        payment.setAmount(order.getTotalAmount());
        payment.setCurrency(gatewayOrder.currency() == null ? properties.currency() : gatewayOrder.currency());
        return paymentRepository.saveAndFlush(payment);
    }

    private static boolean belongsTo(Payment payment, PayableOrder order) {
        PayableOrder owner = payment.payableOrder();
        return owner != null && owner.getOrderType() == order.getOrderType() && owner.getId().equals(order.getId());
    }

    /** Rupees to paise. */
    public static long toMinor(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}


