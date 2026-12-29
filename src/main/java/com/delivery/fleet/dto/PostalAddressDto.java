package com.delivery.fleet.dto;

import com.delivery.fleet.model.PostalAddress;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Postal address used in requests and responses. */
public record PostalAddressDto(
        @Schema(example = "No. 12, 3rd Cross, HSR Layout")
        @NotBlank @Size(max = 200)
        String addressLine1,

        @Size(max = 200)
        String addressLine2,

        @Schema(example = "Bengaluru")
        @NotBlank @Size(max = 100)
        String city,

        @Schema(example = "Karnataka")
        @NotBlank @Size(max = 100)
        String state,

        @Schema(example = "560102")
        @NotBlank
        @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9 -]{2,9}$", message = "must be a valid postal code")
        String postalCode,

        @Schema(description = "ISO 3166-1 alpha-2, defaults to IN", example = "IN")
        @Pattern(regexp = "^[A-Za-z]{2}$", message = "must be a 2-letter ISO country code")
        String countryCode) {

    public static PostalAddressDto from(PostalAddress a) {
        return new PostalAddressDto(a.getAddressLine1(), a.getAddressLine2(), a.getCity(), a.getState(),
                a.getPostalCode(), a.getCountryCode());
    }
}

