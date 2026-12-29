package com.delivery.grocery.repository;

import com.delivery.grocery.model.GroceryProduct;
import com.delivery.grocery.model.StorageType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GroceryProductRepository extends JpaRepository<GroceryProduct, UUID>,
        JpaSpecificationExecutor<GroceryProduct> {

    Optional<GroceryProduct> findByIdAndCenterId(UUID id, UUID centerId);

    List<GroceryProduct> findByCenterIdAndIdIn(UUID centerId, Collection<UUID> ids);

    /** Row locks (in id order, to avoid deadlocks) for stock reservation / release. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from GroceryProduct p where p.id in :ids order by p.id")
    List<GroceryProduct> lockByIds(@Param("ids") Collection<UUID> ids);

    long countByCenterId(UUID centerId);

    boolean existsByCategoryId(UUID categoryId);

    boolean existsByCenterIdAndSku(UUID centerId, String sku);

    boolean existsByCenterIdAndSkuAndIdNot(UUID centerId, String sku, UUID id);

    boolean existsByCenterIdAndStorageTypeAndActiveTrue(UUID centerId, StorageType storageType);

    /** Product count per category id: {@code [categoryId, count]}; only active products when {@code activeOnly}. */
    @Query("""
            select p.category.id, count(p) from GroceryProduct p
            where p.center.id = :centerId and (:activeOnly = false or p.active = true)
            group by p.category.id
            """)
    List<Object[]> countByCategory(@Param("centerId") UUID centerId, @Param("activeOnly") boolean activeOnly);
}

