package com.delivery.merchant.repository;

import com.delivery.merchant.model.FulfilmentCenterDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FulfilmentCenterDocumentRepository extends JpaRepository<FulfilmentCenterDocument, UUID> {

    List<FulfilmentCenterDocument> findByCenterIdOrderByCreatedAtAsc(UUID centerId);

    Optional<FulfilmentCenterDocument> findByIdAndCenterId(UUID id, UUID centerId);

    long countByCenterId(UUID centerId);
}

