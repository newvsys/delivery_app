package com.delivery.customer.repository;

import com.delivery.customer.model.Customer;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {

    Optional<Customer> findByUserId(UUID userId);

    /** Row lock; serializes address changes of one customer (keeps exactly one primary address). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Customer c where c.user.id = :userId")
    Optional<Customer> findByUserIdForUpdate(@Param("userId") UUID userId);
}

