package com.delivery.customer.service;

import com.delivery.auth.service.AuthResult;
import com.delivery.customer.model.Customer;
import com.delivery.customer.model.CustomerAddress;

import java.util.List;

/** Outcome of a customer registration: the signed-in session plus the new customer profile. */
public record CustomerRegistrationResult(AuthResult auth, Customer customer, List<CustomerAddress> addresses) {
}

