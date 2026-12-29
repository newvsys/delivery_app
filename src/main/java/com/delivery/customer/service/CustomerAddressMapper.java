package com.delivery.customer.service;

import com.delivery.customer.dto.AddressRequest;
import com.delivery.customer.model.AddressLabel;
import com.delivery.customer.model.CustomerAddress;

import java.util.Locale;

/** Copies (and normalizes) the fields of an {@link AddressRequest} onto a {@link CustomerAddress}. */
final class CustomerAddressMapper {

    static final String DEFAULT_COUNTRY = "IN";

    private CustomerAddressMapper() {
    }

    /** Overwrites all address fields; does not touch the customer or the default flag. */
    static void apply(CustomerAddress address, AddressRequest request) {
        address.setLabel(request.label() == null ? AddressLabel.HOME : request.label());
        address.setAddressLine1(request.addressLine1().trim());
        address.setAddressLine2(trimToNull(request.addressLine2()));
        address.setLandmark(trimToNull(request.landmark()));
        address.setCity(request.city().trim());
        address.setState(request.state().trim());
        address.setPostalCode(request.postalCode().trim().toUpperCase(Locale.ROOT));
        address.setCountryCode(request.countryCode() == null
                ? DEFAULT_COUNTRY : request.countryCode().toUpperCase(Locale.ROOT));
        address.setLatitude(request.latitude());
        address.setLongitude(request.longitude());
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

