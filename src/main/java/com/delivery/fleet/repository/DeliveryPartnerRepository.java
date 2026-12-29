package com.delivery.fleet.repository;

import com.delivery.fleet.model.DeliveryPartner;
import com.delivery.fleet.model.VerificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DeliveryPartnerRepository extends JpaRepository<DeliveryPartner, UUID> {

    @EntityGraph(attributePaths = "user")
    Optional<DeliveryPartner> findByUserId(UUID userId);

    @EntityGraph(attributePaths = "user")
    Optional<DeliveryPartner> findWithUserById(UUID id);

    Optional<DeliveryPartner> findByPartnerCode(String partnerCode);

    boolean existsByPartnerCode(String partnerCode);

    boolean existsByGstin(String gstin);

    @EntityGraph(attributePaths = "user")
    Page<DeliveryPartner> findByVerificationStatus(VerificationStatus status, Pageable pageable);

    long countByVerificationStatus(VerificationStatus status);

    @EntityGraph(attributePaths = "user")
    Page<DeliveryPartner> findAllBy(Pageable pageable);
}

