package com.delivery.menu.repository;

import com.delivery.menu.model.FoodType;
import com.delivery.menu.model.MenuItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MenuItemRepository extends JpaRepository<MenuItem, UUID> {

    @EntityGraph(attributePaths = {"variants", "category"})
    List<MenuItem> findByVendorIdOrderByDisplayOrderAscCreatedAtAsc(UUID vendorId);

    @EntityGraph(attributePaths = {"variants", "category"})
    Optional<MenuItem> findByIdAndVendorId(UUID id, UUID vendorId);

    long countByVendorId(UUID vendorId);

    boolean existsByCategoryId(UUID categoryId);

    /**
     * Listed dishes (item and category active) of the given outlets whose name or description matches the
     * lower-cased LIKE pattern (escape character {@code !}); {@code foodType} null = any.
     */
    @Query("""
            select i from MenuItem i join i.category c
            where i.vendor.id in :vendorIds
              and i.active = true and c.active = true
              and (lower(i.name) like :pattern escape '!' or lower(i.description) like :pattern escape '!')
              and (:foodType is null or i.foodType = :foodType)
            """)
    Page<MenuItem> searchListed(@Param("vendorIds") Collection<UUID> vendorIds,
                                @Param("pattern") String pattern,
                                @Param("foodType") FoodType foodType,
                                Pageable pageable);
}

