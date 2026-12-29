package com.delivery.fleet.repository;

import com.delivery.fleet.model.DeliveryPartnerDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeliveryPartnerDocumentRepository extends JpaRepository<DeliveryPartnerDocument, UUID> {

    List<DeliveryPartnerDocument> findByPartnerIdOrderByCreatedAtAsc(UUID partnerId);

    Optional<DeliveryPartnerDocument> findByIdAndPartnerId(UUID id, UUID partnerId);

    long countByPartnerId(UUID partnerId);
}

