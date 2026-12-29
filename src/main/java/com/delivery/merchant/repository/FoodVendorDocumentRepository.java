package com.delivery.merchant.repository;

import com.delivery.merchant.model.FoodVendorDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FoodVendorDocumentRepository extends JpaRepository<FoodVendorDocument, UUID> {

    List<FoodVendorDocument> findByVendorIdOrderByCreatedAtAsc(UUID vendorId);

    Optional<FoodVendorDocument> findByIdAndVendorId(UUID id, UUID vendorId);

    long countByVendorId(UUID vendorId);
}

