package com.delivery.payment.gateway;

import java.util.Map;
import java.util.Optional;

/**
 * Online payment provider. Amounts are in the smallest currency unit (paise for INR). Implementations throw
 * {@link com.delivery.common.exception.ApiException} with {@code PAYMENT_GATEWAY_ERROR} when the provider fails.
 */
public interface PaymentGateway {

    /** Creates a provider order the customer pays in the checkout (Razorpay order, auto-captured). */
    GatewayOrder createOrder(long amountMinor, String currency, String receipt, Map<String, String> notes);

    /** Id of a captured payment of the provider order, if any (used before expiring an unpaid order). */
    Optional<String> findCapturedPayment(String providerOrderId);

    /** Full / partial refund of a captured payment; returns the refund id. */
    String refund(String providerPaymentId, long amountMinor, Map<String, String> notes);

    /** Checks the signature the checkout returns on success: HMAC-SHA256(orderId|paymentId, keySecret). */
    boolean isValidPaymentSignature(String providerOrderId, String providerPaymentId, String signature);

    /** Checks a webhook: HMAC-SHA256(rawBody, webhookSecret); false when webhooks are not configured. */
    boolean isValidWebhookSignature(String payload, String signature);

    /** Public key id for the client-side checkout. */
    String keyId();

    record GatewayOrder(String id, long amountMinor, String currency) {
    }
}

