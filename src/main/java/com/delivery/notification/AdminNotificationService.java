package com.delivery.notification;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.config.EmailNotificationProperties;
import com.delivery.notification.Msg91EmailClient.EmailRecipient;
import com.delivery.notification.dto.EmailSettingsResponse;
import com.delivery.notification.dto.TestEmailRequest;
import com.delivery.notification.dto.TestEmailResponse;
import com.delivery.order.model.OrderType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Admin view of the order e-mail setup and test mails (MSG91). */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminNotificationService {

    private final EmailNotificationProperties properties;
    private final Msg91EmailClient emailClient;

    public EmailSettingsResponse settings() {
        return new EmailSettingsResponse(properties.enabled(), properties.isConfigured(), "MSG91", properties.apiUrl(),
                properties.domain(), properties.fromEmail(), properties.fromName(), properties.adminEmails(),
                properties.customerStatusTemplateId(), properties.customerDeliveredTemplateId(),
                properties.adminStatusTemplateId(), properties.adminDeliveredTemplateId());
    }

    /** Sends a sample order mail synchronously; works even when automatic e-mails are disabled. */
    public TestEmailResponse sendTest(UUID adminId, TestEmailRequest request) {
        if (!properties.isConfigured()) {
            throw new ApiException(ErrorCode.EMAIL_NOT_CONFIGURED,
                    "Set the MSG91 auth key, e-mail domain and sender address first.");
        }
        String templateId = request.templateId() != null && !request.templateId().isBlank()
                ? request.templateId().trim() : properties.customerTemplate(request.delivered());
        if (templateId == null || templateId.isBlank()) {
            throw new ApiException(ErrorCode.EMAIL_NOT_CONFIGURED, "No MSG91 e-mail template id is configured.");
        }
        Instant now = Instant.now();
        OrderStatusChangedEvent sample = new OrderStatusChangedEvent(OrderType.GROCERY, UUID.randomUUID(),
                "G000000-TEST01", request.delivered() ? OrderStatusChangedEvent.DELIVERED : "OUT_FOR_DELIVERY",
                "Test Customer", request.email(), "+919999999999", "Test Store", new BigDecimal("249.00"), 3,
                "ONLINE", "PAID", "12 Test Street, Test City, Test State, 600001", null, now,
                request.delivered() ? now : null);
        boolean accepted = emailClient.send(templateId, List.of(new EmailRecipient(request.email(), "Test Customer")),
                OrderEmailNotifier.variables(sample));
        log.info("Test e-mail requested by admin: adminId={} templateId={} accepted={}", adminId, templateId, accepted);
        if (!accepted) {
            throw new ApiException(ErrorCode.EMAIL_PROVIDER_ERROR);
        }
        return new TestEmailResponse(true, request.email(), templateId);
    }
}

