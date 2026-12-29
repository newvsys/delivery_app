package com.delivery.fleet.repository;

import com.delivery.fleet.model.DeliveryPersonDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeliveryPersonDocumentRepository extends JpaRepository<DeliveryPersonDocument, UUID> {

    List<DeliveryPersonDocument> findByPersonIdOrderByCreatedAtAsc(UUID personId);

    Optional<DeliveryPersonDocument> findByIdAndPersonId(UUID id, UUID personId);

    long countByPersonId(UUID personId);
}

