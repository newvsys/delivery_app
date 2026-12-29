package com.delivery.merchant.repository;

import com.delivery.fleet.model.VerificationStatus;
import com.delivery.merchant.model.FoodVendor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FoodVendorRepository extends JpaRepository<FoodVendor, UUID> {

    @EntityGraph(attributePaths = "user")
    Optional<FoodVendor> findByUserId(UUID userId);

    @EntityGraph(attributePaths = "user")
    Optional<FoodVendor> findWithUserById(UUID id);

    boolean existsByFssaiLicenceNumber(String fssaiLicenceNumber);

    @EntityGraph(attributePaths = "user")
    Page<FoodVendor> findByVerificationStatus(VerificationStatus status, Pageable pageable);

    long countByVerificationStatus(VerificationStatus status);

    @EntityGraph(attributePaths = "user")
    Page<FoodVendor> findAllBy(Pageable pageable);

    /** Outlets with the given status inside a latitude / longitude bounding box (nearby search pre-filter). */
    @Query("""
            select v from FoodVendor v
            where v.verificationStatus = :status
              and v.latitude between :minLatitude and :maxLatitude
              and v.longitude between :minLongitude and :maxLongitude
            """)
    List<FoodVendor> findInBoundingBox(@Param("status") VerificationStatus status,
                                       @Param("minLatitude") BigDecimal minLatitude,
                                       @Param("maxLatitude") BigDecimal maxLatitude,
                                       @Param("minLongitude") BigDecimal minLongitude,
                                       @Param("maxLongitude") BigDecimal maxLongitude);
}

