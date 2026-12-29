package com.delivery.menu.repository;

import com.delivery.menu.model.MenuCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MenuCategoryRepository extends JpaRepository<MenuCategory, UUID> {

    List<MenuCategory> findByVendorIdOrderByDisplayOrderAscCreatedAtAsc(UUID vendorId);

    Optional<MenuCategory> findByIdAndVendorId(UUID id, UUID vendorId);

    long countByVendorId(UUID vendorId);

    boolean existsByVendorIdAndNameKey(UUID vendorId, String nameKey);

    boolean existsByVendorIdAndNameKeyAndIdNot(UUID vendorId, String nameKey, UUID id);
}

