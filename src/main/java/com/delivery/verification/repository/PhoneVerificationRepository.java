package com.delivery.verification.repository;

import com.delivery.verification.model.PhoneVerification;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PhoneVerificationRepository extends JpaRepository<PhoneVerification, UUID> {

    /** Row lock so concurrent verify / register calls on the same verification are serialized. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PhoneVerification p where p.id = :id")
    Optional<PhoneVerification> findByIdForUpdate(@Param("id") UUID id);

    long countByPhoneAndCreatedAtAfter(String phone, Instant since);
}

