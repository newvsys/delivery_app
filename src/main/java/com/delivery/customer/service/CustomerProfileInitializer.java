package com.delivery.customer.service;

import com.delivery.auth.service.AccountRegisteredEvent;
import com.delivery.customer.model.Customer;
import com.delivery.customer.repository.CustomerRepository;
import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the customer profile ({@code customers} row) for accounts registered via
 * {@code POST /v1/auth/register} when the account's role is {@link Role#CUSTOMER}.
 * <p>
 * Runs synchronously inside the registration transaction, so the account and the profile are
 * created (or rolled back) together. Only the details available at that point are stored; the
 * name, email and phone live in {@code users}, and terms acceptance is not recorded because
 * that endpoint does not capture it.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CustomerProfileInitializer {

    private final CustomerRepository customerRepository;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onAccountRegistered(AccountRegisteredEvent event) {
        User user = event.user();
        if (user.getRole() != Role.CUSTOMER) {
            return;
        }
        if (customerRepository.findByUserId(user.getId()).isPresent()) {
            return;
        }
        Customer customer = customerRepository.save(Customer.newFor(user));
        log.info("Customer profile created on registration: userId={} customerId={}",
                user.getId(), customer.getId());
    }
}

