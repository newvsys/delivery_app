package com.delivery.fleet.dto;

import com.delivery.fleet.model.DocumentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Admin decision on a single document. */
public record DocumentDecisionRequest(
        @Schema(allowableValues = {"VERIFIED", "REJECTED"})
        @NotNull
        DocumentStatus status,

        @Schema(description = "Required when REJECTED")
        @Size(max = 500)
        String reason) {
}

