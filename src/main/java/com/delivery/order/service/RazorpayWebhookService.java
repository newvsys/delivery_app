package com.delivery.order.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.payment.gateway.PaymentGateway;
import com.delivery.payment.repository.PaymentRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Razorpay webhook: verifies the signature, then routes the payment event to the grocery or the food order the
 * Razorpay order belongs to. Handles {@code payment.captured} / {@code order.paid} (confirm) and
 * {@code payment.failed} (record); other events and unknown Razorpay orders are ignored.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RazorpayWebhookService {

    private final PaymentGateway gateway;
    private final PaymentRepository paymentRepository;
    private final GroceryOrderPaymentService groceryPayments;
    private final FoodOrderPaymentService foodPayments;
    private final ObjectMapper objectMapper;

    /** Throws INVALID_PAYMENT_SIGNATURE (400) for a bad signature. */
    @Transactional
    public void handle(String payload, String signature) {
        if (!gateway.isValidWebhookSignature(payload, signature)) {
            log.warn("Rejected Razorpay webhook with an invalid signature");
            throw new ApiException(ErrorCode.INVALID_PAYMENT_SIGNATURE);
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(payload);
        } catch (JsonProcessingException e) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        }
        String event = root.path("event").asText("");
        JsonNode entity = root.path("payload").path("payment").path("entity");
        String razorpayOrderId = text(entity, "order_id");
        boolean captured = event.equals("payment.captured") || event.equals("order.paid");
        if ((!captured && !event.equals("payment.failed")) || razorpayOrderId == null) {
            log.debug("Razorpay webhook ignored: event={}", event);
            return;
        }
        RazorpayPaymentEvent paymentEvent = new RazorpayPaymentEvent(captured, razorpayOrderId, text(entity, "id"),
                entity.path("amount").asLong(-1), text(entity, "error_code"), text(entity, "error_description"));

        Optional<UUID> groceryOrderId = paymentRepository.findOrderIdByProviderOrderId(razorpayOrderId);
        if (groceryOrderId.isPresent()) {
            groceryPayments.applyWebhookEvent(groceryOrderId.get(), paymentEvent);
            return;
        }
        Optional<UUID> foodOrderId = paymentRepository.findFoodOrderIdByProviderOrderId(razorpayOrderId);
        if (foodOrderId.isPresent()) {
            foodPayments.applyWebhookEvent(foodOrderId.get(), paymentEvent);
            return;
        }
        log.warn("Razorpay webhook for an unknown order: event={} razorpayOrderId={}", event, razorpayOrderId);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() || value.asText().isBlank() ? null : value.asText();
    }
}


