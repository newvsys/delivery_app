package com.delivery.customer.dto;

import com.delivery.customer.model.Customer;
import com.delivery.customer.model.CustomerAddress;
import com.delivery.customer.model.Gender;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Customer-specific profile data. Identity fields (name, email, phone) are in {@code UserResponse}. */
public record CustomerResponse(
        UUID id,
        LocalDate dateOfBirth,
        Gender gender,
        String preferredLanguage,
        boolean marketingOptIn,
        Instant termsAcceptedAt,
        List<AddressResponse> addresses,
        Instant createdAt) {

    public static CustomerResponse from(Customer customer, List<CustomerAddress> addresses) {
        return new CustomerResponse(
                customer.getId(),
                customer.getDateOfBirth(),
                customer.getGender(),
                customer.getPreferredLanguage(),
                customer.isMarketingOptIn(),
                customer.getTermsAcceptedAt(),
                addresses.stream().map(AddressResponse::from).toList(),
                customer.getCreatedAt());
    }
}

