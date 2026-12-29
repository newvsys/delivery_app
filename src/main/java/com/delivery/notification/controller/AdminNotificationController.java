package com.delivery.notification.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.notification.AdminNotificationService;
import com.delivery.notification.AdminPushService;
import com.delivery.notification.dto.AdminOrderPushRequest;
import com.delivery.notification.dto.AdminPushRequest;
import com.delivery.notification.dto.EmailSettingsResponse;
import com.delivery.notification.dto.PushSendResponse;
import com.delivery.notification.dto.PushSettingsResponse;
import com.delivery.notification.dto.TestEmailRequest;
import com.delivery.notification.dto.TestEmailResponse;
import com.delivery.order.model.OrderType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Admin notification tools: order e-mails (MSG91) and push notifications (Firebase Cloud Messaging). */
@RestController
@RequestMapping("/v1/admin/notifications")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Admin - Notifications", description = "Order e-mail / push settings, test mails and custom pushes")
public class AdminNotificationController {

    private final AdminNotificationService notificationService;
    private final AdminPushService pushService;

    @Operation(summary = "Current order e-mail settings (MSG91 domain, sender, templates, admin recipients)")
    @GetMapping("/email/settings")
    public EmailSettingsResponse settings() {
        return notificationService.settings();
    }

    @Operation(summary = "Send a sample order e-mail to check the MSG91 setup / a template",
            description = "502 EMAIL_PROVIDER_ERROR when MSG91 rejects the request; 409 EMAIL_NOT_CONFIGURED when settings are missing.")
    @PostMapping("/email/test")
    public TestEmailResponse test(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody TestEmailRequest request) {
        return notificationService.sendTest(UUID.fromString(jwt.getSubject()), request);
    }

    // ---------------------------------------------------------------- push (Firebase Cloud Messaging)

    @Operation(summary = "Push notification settings (Firebase enabled / initialized)")
    @GetMapping("/push/settings")
    public PushSettingsResponse pushSettings() {
        return pushService.settings();
    }

    @Operation(summary = "Send a custom push to users (userIds) or to every user of a role",
            description = "E.g. information / announcements to customers or delivery persons. "
                    + "409 PUSH_NOT_CONFIGURED when Firebase is not set up.")
    @PostMapping("/push/send")
    public PushSendResponse sendPush(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AdminPushRequest request) {
        return pushService.send(UUID.fromString(jwt.getSubject()), request);
    }

    @Operation(summary = "Send information about an order to its customer / delivery person / store or restaurant")
    @PostMapping("/push/orders/{orderType}/{orderId}")
    public PushSendResponse sendOrderPush(@AuthenticationPrincipal Jwt jwt, @PathVariable OrderType orderType,
                                          @PathVariable UUID orderId,
                                          @Valid @RequestBody AdminOrderPushRequest request) {
        return pushService.sendOrderMessage(UUID.fromString(jwt.getSubject()), orderType, orderId, request);
    }
}

