package com.delivery.payment.controller;

import com.delivery.order.service.RazorpayWebhookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Razorpay webhook (public; authenticated by the {@code X-Razorpay-Signature} HMAC of the raw body).
 * Configure in the Razorpay dashboard: URL {@code https://<host>/api/v1/payments/razorpay/webhook}, events
 * {@code payment.captured}, {@code payment.failed}, {@code order.paid}.
 */
@RestController
@RequestMapping("/v1/payments/razorpay")
@RequiredArgsConstructor
@Tag(name = "Payments", description = "Payment provider callbacks")
public class RazorpayWebhookController {

    private final RazorpayWebhookService webhookService;

    @Operation(summary = "Razorpay webhook (called by Razorpay, not by apps)",
            description = "Routes the payment event to the grocery or food order the Razorpay order belongs to.")
    @PostMapping("/webhook")
    public ResponseEntity<Void> webhook(@RequestBody String payload,
                                        @RequestHeader(name = "X-Razorpay-Signature", required = false) String signature) {
        webhookService.handle(payload, signature);
        return ResponseEntity.ok().build();
    }
}

