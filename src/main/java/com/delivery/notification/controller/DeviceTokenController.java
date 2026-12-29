package com.delivery.notification.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.notification.push.DeviceTokenService;
import com.delivery.notification.push.DeviceTokenService.DeviceTokenResponse;
import com.delivery.notification.push.DeviceTokenService.RegisterDeviceTokenRequest;
import com.delivery.notification.push.DeviceTokenService.UnregisterDeviceTokenRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * FCM device tokens of the signed-in user (any role). Apps register their token after sign-in / token refresh and
 * unregister it on logout, so order pushes reach the right devices.
 */
@RestController
@RequestMapping("/v1/notifications/device-tokens")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Push notifications", description = "Firebase Cloud Messaging device tokens of the signed-in user")
public class DeviceTokenController {

    private final DeviceTokenService deviceTokenService;

    @Operation(summary = "Register / refresh this device's FCM token (idempotent)")
    @PostMapping
    public DeviceTokenResponse register(@AuthenticationPrincipal Jwt jwt,
                                        @Valid @RequestBody RegisterDeviceTokenRequest request) {
        return deviceTokenService.register(userId(jwt), request);
    }

    @Operation(summary = "Unregister an FCM token (e.g. on logout)")
    @PostMapping("/unregister")
    public ResponseEntity<Void> unregister(@AuthenticationPrincipal Jwt jwt,
                                           @Valid @RequestBody UnregisterDeviceTokenRequest request) {
        deviceTokenService.unregister(userId(jwt), request.token());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Active devices of the signed-in user (tokens are not returned)")
    @GetMapping
    public List<DeviceTokenResponse> myDevices(@AuthenticationPrincipal Jwt jwt) {
        return deviceTokenService.myTokens(userId(jwt));
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

