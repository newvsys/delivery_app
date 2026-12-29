package com.delivery.customer.service;

import com.delivery.auth.service.AuthResult;
import com.delivery.auth.service.AuthService;
import com.delivery.auth.service.ClientContext;
import com.delivery.auth.service.NewAccount;
import com.delivery.common.util.IdentifierNormalizer;
import com.delivery.customer.dto.AddressRequest;
import com.delivery.customer.dto.CustomerRegistrationRequest;
import com.delivery.customer.model.Customer;
import com.delivery.customer.model.CustomerAddress;
import com.delivery.customer.repository.CustomerAddressRepository;
import com.delivery.customer.repository.CustomerRepository;
import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import com.delivery.verification.service.PhoneVerificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Customer self-registration: creates the account (users), the customer profile (customers) and an
 * optional first delivery address (customer_addresses) atomically, then signs the customer in.
 * The phone number must have been verified via OTP (MSG91) beforehand.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerRegistrationService {

    private final AuthService authService;
    private final CustomerRepository customerRepository;
    private final CustomerAddressRepository addressRepository;
    private final PhoneVerificationService phoneVerificationService;

    @Transactional
    public CustomerRegistrationResult register(CustomerRegistrationRequest request, ClientContext client) {
        // Single use; rolled back to VERIFIED (re-usable) if the registration fails
        phoneVerificationService.consume(request.phoneVerificationId(),
                IdentifierNormalizer.normalizePhone(request.phone()));

        User user = authService.createAccount(
                new NewAccount(request.fullName(), request.email(), request.phone(), request.password()),
                Role.CUSTOMER);
        user.setPhoneVerified(true);

        Customer customer = Customer.newFor(user);
        customer.setDateOfBirth(request.dateOfBirth());
        customer.setGender(request.gender());
        if (request.preferredLanguage() != null) {
            customer.setPreferredLanguage(request.preferredLanguage());
        }
        customer.setMarketingOptIn(Boolean.TRUE.equals(request.marketingOptIn()));
        customer.setTermsAcceptedAt(Instant.now());
        customer = customerRepository.save(customer);

        List<CustomerAddress> addresses = request.address() == null
                ? List.of()
                : List.of(addressRepository.save(toDefaultAddress(customer, request.address())));

        AuthResult auth = authService.signIn(user, client);
        log.info("Customer registered: userId={} customerId={} clientType={}",
                user.getId(), customer.getId(), client.clientType());
        return new CustomerRegistrationResult(auth, customer, addresses);
    }

    private static CustomerAddress toDefaultAddress(Customer customer, AddressRequest request) {
        CustomerAddress address = new CustomerAddress();
        address.setCustomer(customer);
        CustomerAddressMapper.apply(address, request);
        // The first address is always the primary one, regardless of request.isDefault()
        address.setDefaultAddress(true);
        return address;
    }
}

