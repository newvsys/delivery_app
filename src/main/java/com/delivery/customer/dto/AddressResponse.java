package com.delivery.customer.dto;

import com.delivery.customer.model.AddressLabel;
import com.delivery.customer.model.CustomerAddress;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AddressResponse(
        UUID id,
        AddressLabel label,
        String addressLine1,
        String addressLine2,
        String landmark,
        String city,
        String state,
        String postalCode,
        String countryCode,
        BigDecimal latitude,
        BigDecimal longitude,
        boolean isDefault,
        Instant createdAt) {

    public static AddressResponse from(CustomerAddress address) {
        return new AddressResponse(
                address.getId(),
                address.getLabel(),
                address.getAddressLine1(),
                address.getAddressLine2(),
                address.getLandmark(),
                address.getCity(),
                address.getState(),
                address.getPostalCode(),
                address.getCountryCode(),
                address.getLatitude(),
                address.getLongitude(),
                address.isDefaultAddress(),
                address.getCreatedAt());
    }
}

