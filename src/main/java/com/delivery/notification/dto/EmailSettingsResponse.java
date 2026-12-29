package com.delivery.notification.dto;

import java.util.List;

/** Current order e-mail configuration (never includes the auth key). */
public record EmailSettingsResponse(
        boolean enabled,
        boolean configured,
        String provider,
        String apiUrl,
        String domain,
        String fromEmail,
        String fromName,
        List<String> adminRecipients,
        String customerStatusTemplateId,
        String customerDeliveredTemplateId,
        String adminStatusTemplateId,
        String adminDeliveredTemplateId) {
}

