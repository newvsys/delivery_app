package com.delivery.fleet.repository;

import com.delivery.fleet.model.DeliveryPartnerPersonMapping;
import com.delivery.fleet.model.PartnerPersonStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeliveryPartnerPersonMappingRepository extends JpaRepository<DeliveryPartnerPersonMapping, UUID> {

    Optional<DeliveryPartnerPersonMapping> findByPartnerIdAndPersonId(UUID partnerId, UUID personId);

    @EntityGraph(attributePaths = "partner")
    List<DeliveryPartnerPersonMapping> findByPersonIdOrderByCreatedAtDesc(UUID personId);

    @EntityGraph(attributePaths = "partner")
    List<DeliveryPartnerPersonMapping> findByPersonIdAndStatusIn(UUID personId, Collection<PartnerPersonStatus> statuses);

    boolean existsByPersonIdAndStatus(UUID personId, PartnerPersonStatus status);

    @EntityGraph(attributePaths = {"person", "person.user"})
    Page<DeliveryPartnerPersonMapping> findByPartnerId(UUID partnerId, Pageable pageable);

    @EntityGraph(attributePaths = {"person", "person.user"})
    Page<DeliveryPartnerPersonMapping> findByPartnerIdAndStatus(UUID partnerId, PartnerPersonStatus status, Pageable pageable);
}

