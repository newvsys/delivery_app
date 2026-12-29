package com.delivery.dispatch.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Rider's current GPS position (send every few seconds while online for live tracking). */
public record LocationRequest(
        @Schema(example = "12.911600")
        @NotNull @DecimalMin("-90.0") @DecimalMax("90.0")
        BigDecimal latitude,

        @Schema(example = "77.638900")
        @NotNull @DecimalMin("-180.0") @DecimalMax("180.0")
        BigDecimal longitude) {
}

