package com.delivery.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Reason for a store cancellation or a failed delivery (shown to the customer). */
public record ReasonRequest(
        @Schema(example = "Customer not reachable at the address")
        @NotBlank @Size(max = 300)
        String reason) {
}

