package com.delivery.grocery.repository;

import com.delivery.grocery.model.GroceryCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GroceryCategoryRepository extends JpaRepository<GroceryCategory, UUID> {

    List<GroceryCategory> findByCenterIdOrderByDisplayOrderAscCreatedAtAsc(UUID centerId);

    Optional<GroceryCategory> findByIdAndCenterId(UUID id, UUID centerId);

    long countByCenterId(UUID centerId);

    /** {@code Parent_Id} (not {@code ParentId}): the entity's {@code getParentId()} helper is not a JPA attribute. */
    boolean existsByParent_Id(UUID parentId);

    boolean existsByCenterIdAndNameKey(UUID centerId, String nameKey);

    boolean existsByCenterIdAndNameKeyAndIdNot(UUID centerId, String nameKey, UUID id);
}

