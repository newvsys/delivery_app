package com.delivery.payment.gateway;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.config.RazorpayProperties;
import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Refund;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** {@link PaymentGateway} backed by the Razorpay Java SDK. */
@Slf4j
@Component
public class RazorpayPaymentGateway implements PaymentGateway {

    private final RazorpayProperties properties;
    private final RazorpayClient client;

    public RazorpayPaymentGateway(RazorpayProperties properties) {
        this.properties = properties;
        try {
            this.client = new RazorpayClient(properties.keyId(), properties.keySecret());
        } catch (RazorpayException e) {
            throw new IllegalStateException("Could not initialise the Razorpay client", e);
        }
    }

    @Override
    public GatewayOrder createOrder(long amountMinor, String currency, String receipt, Map<String, String> notes) {
        JSONObject request = new JSONObject();
        request.put("amount", amountMinor);
        request.put("currency", currency);
        request.put("receipt", receipt);
        // auto-capture so the payment can be refunded later without a separate capture call
        request.put("payment_capture", 1);
        request.put("notes", new JSONObject(notes));
        try {
            Order order = client.orders.create(request);
            String id = order.get("id");
            log.info("Razorpay order created: id={} receipt={} amount={}", id, receipt, amountMinor);
            return new GatewayOrder(id, ((Number) order.get("amount")).longValue(), order.get("currency"));
        } catch (RazorpayException | RuntimeException e) {
            log.error("Razorpay order creation failed: receipt={} error={}", receipt, e.getMessage());
            throw new ApiException(ErrorCode.PAYMENT_GATEWAY_ERROR);
        }
    }

    @Override
    public Optional<String> findCapturedPayment(String providerOrderId) {
        try {
            List<com.razorpay.Payment> payments = client.orders.fetchPayments(providerOrderId);
            return payments.stream()
                    .filter(p -> "captured".equals(p.get("status")))
                    .map(p -> (String) p.get("id"))
                    .findFirst();
        } catch (RazorpayException | RuntimeException e) {
            log.warn("Razorpay payment lookup failed: orderId={} error={}", providerOrderId, e.getMessage());
            throw new ApiException(ErrorCode.PAYMENT_GATEWAY_ERROR);
        }
    }

    @Override
    public String refund(String providerPaymentId, long amountMinor, Map<String, String> notes) {
        JSONObject request = new JSONObject();
        request.put("amount", amountMinor);
        request.put("speed", "normal");
        request.put("notes", new JSONObject(notes));
        try {
            Refund refund = client.payments.refund(providerPaymentId, request);
            String id = refund.get("id");
            log.info("Razorpay refund created: paymentId={} refundId={} amount={}", providerPaymentId, id, amountMinor);
            return id;
        } catch (RazorpayException | RuntimeException e) {
            log.error("Razorpay refund failed: paymentId={} error={}", providerPaymentId, e.getMessage());
            throw new ApiException(ErrorCode.PAYMENT_GATEWAY_ERROR);
        }
    }

    @Override
    public boolean isValidPaymentSignature(String providerOrderId, String providerPaymentId, String signature) {
        return HmacSignatures.matches(providerOrderId + "|" + providerPaymentId, properties.keySecret(), signature);
    }

    @Override
    public boolean isValidWebhookSignature(String payload, String signature) {
        return properties.webhookEnabled() && HmacSignatures.matches(payload, properties.webhookSecret(), signature);
    }

    @Override
    public String keyId() {
        return properties.keyId();
    }
}

