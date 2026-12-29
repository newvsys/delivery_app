package com.delivery.dispatch.dto;

import com.delivery.fleet.model.AvailabilityStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Go online / offline; going online needs the current location (here or via PUT /me/location). */
public record AvailabilityRequest(
        @Schema(description = "ONLINE or OFFLINE (BUSY is set automatically while carrying orders)", example = "ONLINE")
        @NotNull
        AvailabilityStatus status,

        @Schema(example = "12.911600")
        @DecimalMin("-90.0") @DecimalMax("90.0")
        BigDecimal latitude,

        @Schema(example = "77.638900")
        @DecimalMin("-180.0") @DecimalMax("180.0")
        BigDecimal longitude) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "status must be ONLINE or OFFLINE")
    public boolean isStatusSettable() {
        return status != AvailabilityStatus.BUSY;
    }

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "latitude and longitude must be provided together")
    public boolean isCoordinatesPaired() {
        return (latitude == null) == (longitude == null);
    }
}

