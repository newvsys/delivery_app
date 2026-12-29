package com.delivery.notification.dto;

import com.delivery.user.model.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Custom push from an admin: to given users or to every user with a role (exactly one of them). */
public record AdminPushRequest(
        @Schema(description = "Target user ids (customers, riders, ...)") @Size(max = 500) List<UUID> userIds,
        @Schema(description = "Or: every active user with this role, e.g. CUSTOMER or DELIVERY_PERSON") Role role,
        @Schema(example = "Heavy rain in your area") @NotBlank @Size(max = 100) String title,
        @Schema(example = "Deliveries may take 10-15 minutes longer today.") @NotBlank @Size(max = 500) String body,
        @Schema(description = "Optional extra data for the app (string values)") Map<String, String> data) {
}

