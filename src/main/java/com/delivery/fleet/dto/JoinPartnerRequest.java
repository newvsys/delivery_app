package com.delivery.fleet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record JoinPartnerRequest(
        @Schema(example = "DPX7K2M9")
        @NotBlank
        @Pattern(regexp = "^[A-Za-z0-9]{4,12}$", message = "must be a valid partner code")
        String partnerCode) {
}

