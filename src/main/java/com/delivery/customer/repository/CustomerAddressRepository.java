package com.delivery.customer.repository;

import com.delivery.customer.model.CustomerAddress;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerAddressRepository extends JpaRepository<CustomerAddress, UUID> {

    /** Default address first, then oldest first. */
    List<CustomerAddress> findByCustomerIdOrderByDefaultAddressDescCreatedAtAsc(UUID customerId);

    /** Scoped lookup so a customer can never read or change another customer's address. */
    Optional<CustomerAddress> findByIdAndCustomerId(UUID id, UUID customerId);

    long countByCustomerId(UUID customerId);
}

