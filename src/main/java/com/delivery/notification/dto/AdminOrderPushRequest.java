package com.delivery.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.Set;

/** Information about one order pushed by an admin to the people involved in it. */
public record AdminOrderPushRequest(
        @Schema(description = "CUSTOMER, DELIVERY_PERSON, MERCHANT (store / restaurant)", example = "[\"CUSTOMER\"]")
        @NotEmpty Set<Audience> audiences,
        @Schema(example = "Update on your order") @NotBlank @Size(max = 100) String title,
        @Schema(example = "Your order is slightly delayed due to traffic.") @NotBlank @Size(max = 500) String body) {

    public enum Audience { CUSTOMER, DELIVERY_PERSON, MERCHANT }
}

