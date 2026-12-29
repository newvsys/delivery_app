package com.delivery.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.List;

/**
 * Transactional e-mail settings (MSG91 Email API, {@code POST /api/v5/email/send}) bound from {@code app.email.*}.
 * The auth key must come from the environment, never from source control.
 *
 * @param enabled                     master switch; when false no e-mail is sent (only logged)
 * @param apiUrl                      MSG91 e-mail send endpoint
 * @param authKey                     MSG91 auth key (same account as the OTP widget)
 * @param domain                      sending domain verified in MSG91, e.g. mail.example.com
 * @param fromEmail                   sender address (must belong to {@code domain})
 * @param fromName                    sender display name
 * @param adminRecipients             admin / operations mailboxes that receive a copy of every order update
 * @param customerStatusTemplateId    MSG91 template for "order status updated" mails to the customer
 * @param customerDeliveredTemplateId MSG91 template for "order delivered" confirmation mails to the customer
 * @param adminStatusTemplateId       MSG91 template for status mails to admins (blank = customer template)
 * @param adminDeliveredTemplateId    MSG91 template for delivery mails to admins (blank = customer template)
 */
@ConfigurationProperties(prefix = "app.email")
public record EmailNotificationProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("https://control.msg91.com/api/v5/email/send") String apiUrl,
        String authKey,
        String domain,
        String fromEmail,
        @DefaultValue("Delivery") String fromName,
        @DefaultValue List<String> adminRecipients,
        String customerStatusTemplateId,
        String customerDeliveredTemplateId,
        String adminStatusTemplateId,
        String adminDeliveredTemplateId,
        @DefaultValue("5s") Duration connectTimeout,
        @DefaultValue("10s") Duration readTimeout) {

    /** All mandatory settings are present. */
    public boolean isConfigured() {
        return notBlank(apiUrl) && notBlank(authKey) && notBlank(domain) && notBlank(fromEmail);
    }

    public List<String> adminEmails() {
        return adminRecipients == null ? List.of()
                : adminRecipients.stream().filter(EmailNotificationProperties::notBlank).map(String::trim).toList();
    }

    public String customerTemplate(boolean delivered) {
        return delivered && notBlank(customerDeliveredTemplateId) ? customerDeliveredTemplateId : customerStatusTemplateId;
    }

    public String adminTemplate(boolean delivered) {
        String admin = delivered && notBlank(adminDeliveredTemplateId) ? adminDeliveredTemplateId : adminStatusTemplateId;
        return notBlank(admin) ? admin : customerTemplate(delivered);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    /** Never leak the auth key into logs. */
    @Override
    public String toString() {
        return "EmailNotificationProperties[enabled=" + enabled + ", apiUrl=" + apiUrl + ", domain=" + domain
                + ", fromEmail=" + fromEmail + ", adminRecipients=" + adminEmails() + ", authKey=***]";
    }
}

