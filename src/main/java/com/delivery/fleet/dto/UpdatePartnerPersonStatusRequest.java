package com.delivery.fleet.dto;

import com.delivery.fleet.model.PartnerPersonStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Partner decision on a rider: ACTIVE (approve), REJECTED (decline a pending request) or ENDED (remove). */
public record UpdatePartnerPersonStatusRequest(
        @Schema(allowableValues = {"ACTIVE", "REJECTED", "ENDED"})
        @NotNull
        PartnerPersonStatus status) {
}

