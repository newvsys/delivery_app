package com.delivery.customer.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.customer.dto.CustomerProfileResponse;
import com.delivery.customer.dto.CustomerResponse;
import com.delivery.customer.dto.UpdateCustomerRequest;
import com.delivery.customer.model.Customer;
import com.delivery.customer.repository.CustomerAddressRepository;
import com.delivery.customer.repository.CustomerRepository;
import com.delivery.user.dto.UserResponse;
import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import com.delivery.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerService {

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final CustomerAddressRepository addressRepository;

    /**
     * Returns the signed-in customer's profile. Customers created before the profile existed
     * (via /v1/auth/register or a role change by an admin) get an empty profile on first access.
     */
    @Transactional
    public CustomerProfileResponse getMyProfile(UUID userId) {
        User user = loadCustomerUser(userId);
        return toProfile(user, findOrCreate(user, false));
    }

    /** Partial update: only non-null fields of the request are applied. */
    @Transactional
    public CustomerProfileResponse updateMyProfile(UUID userId, UpdateCustomerRequest request) {
        User user = loadCustomerUser(userId);
        Customer customer = findOrCreate(user, true);

        if (request.fullName() != null) {
            user.setFullName(request.fullName().trim());
        }
        if (request.dateOfBirth() != null) {
            customer.setDateOfBirth(request.dateOfBirth());
        }
        if (request.gender() != null) {
            customer.setGender(request.gender());
        }
        if (request.preferredLanguage() != null) {
            customer.setPreferredLanguage(request.preferredLanguage());
        }
        if (request.marketingOptIn() != null) {
            customer.setMarketingOptIn(request.marketingOptIn());
        }
        // flush so updatedAt / version in the response reflect this change
        customerRepository.flush();
        log.info("Customer profile updated: userId={} customerId={}", userId, customer.getId());
        return toProfile(user, customer);
    }

    /**
     * Returns the signed-in customer's profile row, locked for update (creates it if missing).
     * Used by address operations to serialize concurrent changes of one customer.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Customer lockMyCustomer(UUID userId) {
        return findOrCreate(loadCustomerUser(userId), true);
    }

    /** Returns the signed-in customer's profile row without locking (creates it if missing). */
    @Transactional(propagation = Propagation.MANDATORY)
    public Customer getMyCustomer(UUID userId) {
        return findOrCreate(loadCustomerUser(userId), false);
    }

    private User loadCustomerUser(UUID userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));
        if (user.getRole() != Role.CUSTOMER) {
            throw new ApiException(ErrorCode.ACCESS_DENIED);
        }
        return user;
    }

    private Customer findOrCreate(User user, boolean lock) {
        UUID userId = user.getId();
        return (lock ? customerRepository.findByUserIdForUpdate(userId) : customerRepository.findByUserId(userId))
                .orElseGet(() -> {
                    log.info("Creating missing customer profile: userId={}", userId);
                    return customerRepository.saveAndFlush(Customer.newFor(user));
                });
    }

    private CustomerProfileResponse toProfile(User user, Customer customer) {
        return new CustomerProfileResponse(
                UserResponse.from(user),
                CustomerResponse.from(customer,
                        addressRepository.findByCustomerIdOrderByDefaultAddressDescCreatedAtAsc(customer.getId())));
    }
}

