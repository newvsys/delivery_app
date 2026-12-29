package com.delivery.notification;

import com.delivery.config.EmailNotificationProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Thin client for the MSG91 Email API ({@code POST /api/v5/email/send}) using pre-approved MSG91 templates.
 * <pre>
 * {
 *   "recipients": [ { "to": [ {"name": "...", "email": "..."} ], "variables": { "order_id": "..." } } ],
 *   "from": { "name": "...", "email": "..." },
 *   "domain": "mail.example.com",
 *   "template_id": "order_status_update"
 * }
 * </pre>
 * Failures are logged and swallowed: an e-mail must never break an order flow. Never logs the auth key.
 */
@Slf4j
@Component
public class Msg91EmailClient {

    /** One mail: one or more addresses sharing the same template variables. */
    public record EmailRecipient(String email, String name) {
    }

    private final EmailNotificationProperties properties;
    private final RestClient restClient;

    public Msg91EmailClient(EmailNotificationProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.connectTimeout());
        requestFactory.setReadTimeout(properties.readTimeout());
        this.restClient = builder.requestFactory(requestFactory).build();
    }

    /**
     * Sends the template to every recipient (each gets its own mail with the same variables).
     *
     * @return true if MSG91 accepted the request
     */
    public boolean send(String templateId, List<EmailRecipient> recipients, Map<String, String> variables) {
        if (templateId == null || templateId.isBlank() || recipients.isEmpty()) {
            log.warn("MSG91 e-mail skipped: templateId or recipients missing (templateId={})", templateId);
            return false;
        }
        List<Map<String, Object>> recipientEntries = recipients.stream()
                .map(r -> {
                    Map<String, String> to = new LinkedHashMap<>();
                    to.put("email", r.email());
                    if (r.name() != null && !r.name().isBlank()) {
                        to.put("name", r.name());
                    }
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("to", List.of(to));
                    entry.put("variables", variables);
                    return entry;
                })
                .toList();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("recipients", recipientEntries);
        body.put("from", Map.of("email", properties.fromEmail(), "name", properties.fromName()));
        body.put("domain", properties.domain());
        body.put("template_id", templateId);

        try {
            return restClient.post()
                    .uri(properties.apiUrl())
                    .header("authkey", properties.authKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((request, response) -> {
                        String responseBody = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                        if (response.getStatusCode().is2xxSuccessful()) {
                            log.debug("MSG91 e-mail accepted: templateId={} response={}", templateId, responseBody);
                            return true;
                        }
                        log.warn("MSG91 e-mail rejected: templateId={} status={} response={}", templateId,
                                response.getStatusCode().value(), responseBody);
                        return false;
                    });
        } catch (RestClientException ex) {
            log.warn("MSG91 e-mail call failed: templateId={} error={}", templateId, ex.getMessage());
            return false;
        }
    }
}

