package com.delivery.fleet.dto;

import com.delivery.fleet.model.VehicleType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record VehicleRequest(
        @NotNull
        VehicleType vehicleType,

        @Schema(description = "Required for motorized vehicles; spaces and dashes are ignored", example = "KA 01 AB 1234")
        @Pattern(regexp = "^[A-Za-z0-9 -]{4,20}$", message = "must be a valid registration number")
        String registrationNumber,

        @Schema(example = "Honda")
        @Size(max = 50)
        String make,

        @Schema(example = "Activa 6G")
        @Size(max = 50)
        String model,

        @Schema(example = "Black")
        @Size(max = 30)
        String color,

        LocalDate insuranceExpiresOn) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "registrationNumber is required for motorized vehicles")
    public boolean isRegistrationPresentWhenMotorized() {
        return vehicleType == null || !vehicleType.isMotorized()
                || (registrationNumber != null && !registrationNumber.isBlank());
    }
}

