package com.delivery.customer.dto;

import com.delivery.customer.model.AddressLabel;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record AddressRequest(
        @Schema(description = "Defaults to HOME", example = "HOME")
        AddressLabel label,

        @Schema(example = "Flat 402, Green Residency")
        @NotBlank @Size(max = 200)
        String addressLine1,

        @Schema(example = "12th Main Road, Indiranagar")
        @Size(max = 200)
        String addressLine2,

        @Schema(example = "Near Metro Station")
        @Size(max = 100)
        String landmark,

        @Schema(example = "Bengaluru")
        @NotBlank @Size(max = 100)
        String city,

        @Schema(example = "Karnataka")
        @NotBlank @Size(max = 100)
        String state,

        @Schema(example = "560038")
        @NotBlank
        @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9 -]{2,9}$", message = "must be a valid postal code")
        String postalCode,

        @Schema(description = "ISO 3166-1 alpha-2, defaults to IN", example = "IN")
        @Pattern(regexp = "^[A-Za-z]{2}$", message = "must be a 2-letter ISO country code")
        String countryCode,

        @Schema(example = "12.971599")
        @DecimalMin("-90.0") @DecimalMax("90.0")
        BigDecimal latitude,

        @Schema(example = "77.594566")
        @DecimalMin("-180.0") @DecimalMax("180.0")
        BigDecimal longitude,

        @Schema(description = "true makes this the primary address (the previous primary is unset). "
                + "The first address is always primary. Ignored on registration.", example = "false")
        Boolean isDefault) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "latitude and longitude must be provided together")
    public boolean isCoordinatesPaired() {
        return (latitude == null) == (longitude == null);
    }
}

