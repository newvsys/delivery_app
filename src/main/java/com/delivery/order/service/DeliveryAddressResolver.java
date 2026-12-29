package com.delivery.order.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.customer.model.AddressLabel;
import com.delivery.customer.model.Customer;
import com.delivery.customer.model.CustomerAddress;
import com.delivery.customer.repository.CustomerAddressRepository;
import com.delivery.order.dto.CheckoutRequest;
import com.delivery.order.dto.DeliveryLocationRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Resolves the delivery target of a checkout: a saved address of the customer, or the current GPS location. The
 * current location becomes a transient (never persisted) {@link CustomerAddress}, so both cases share the same
 * serviceability checks and the order snapshots the same fields.
 */
@Component
@RequiredArgsConstructor
public class DeliveryAddressResolver {

    static final String CURRENT_LOCATION = "Current location";

    private final CustomerAddressRepository addressRepository;

    public CustomerAddress resolve(Customer customer, CheckoutRequest request) {
        if (request.deliveryLocation() != null) {
            return fromLocation(request.deliveryLocation());
        }
        if (request.addressId() == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Send either addressId or deliveryLocation.");
        }
        return addressRepository.findByIdAndCustomerId(request.addressId(), customer.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.ADDRESS_NOT_FOUND));
    }

    private static CustomerAddress fromLocation(DeliveryLocationRequest l) {
        CustomerAddress a = new CustomerAddress();
        a.setLabel(AddressLabel.OTHER);
        a.setAddressLine1(blank(l.addressLine1()) ? CURRENT_LOCATION + " (" + coordinate(l.latitude()) + ", "
                + coordinate(l.longitude()) + ")" : l.addressLine1().trim());
        a.setAddressLine2(trimToNull(l.addressLine2()));
        a.setLandmark(trimToNull(l.landmark()));
        a.setCity(blank(l.city()) ? "" : l.city().trim());
        a.setState(blank(l.state()) ? "" : l.state().trim());
        a.setPostalCode(blank(l.postalCode()) ? "" : l.postalCode().trim());
        a.setCountryCode("IN");
        a.setLatitude(l.latitude().setScale(6, RoundingMode.HALF_UP));
        a.setLongitude(l.longitude().setScale(6, RoundingMode.HALF_UP));
        return a;
    }

    private static String coordinate(BigDecimal value) {
        return value.setScale(5, RoundingMode.HALF_UP).toPlainString();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String trimToNull(String value) {
        return blank(value) ? null : value.trim();
    }
}

