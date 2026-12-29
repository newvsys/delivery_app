package com.delivery.merchant.repository;

import com.delivery.fleet.model.VerificationStatus;
import com.delivery.merchant.model.FulfilmentCenter;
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

public interface FulfilmentCenterRepository extends JpaRepository<FulfilmentCenter, UUID> {

    @EntityGraph(attributePaths = "user")
    Optional<FulfilmentCenter> findByUserId(UUID userId);

    @EntityGraph(attributePaths = "user")
    Optional<FulfilmentCenter> findWithUserById(UUID id);

    boolean existsByCenterCode(String centerCode);

    boolean existsByFssaiLicenceNumber(String fssaiLicenceNumber);

    @EntityGraph(attributePaths = "user")
    Page<FulfilmentCenter> findByVerificationStatus(VerificationStatus status, Pageable pageable);

    long countByVerificationStatus(VerificationStatus status);

    @EntityGraph(attributePaths = "user")
    Page<FulfilmentCenter> findAllBy(Pageable pageable);

    /** Centers with the given status inside a latitude / longitude bounding box (serviceability pre-filter). */
    @Query("""
            select c from FulfilmentCenter c
            where c.verificationStatus = :status
              and c.latitude between :minLatitude and :maxLatitude
              and c.longitude between :minLongitude and :maxLongitude
            """)
    List<FulfilmentCenter> findInBoundingBox(@Param("status") VerificationStatus status,
                                             @Param("minLatitude") BigDecimal minLatitude,
                                             @Param("maxLatitude") BigDecimal maxLatitude,
                                             @Param("minLongitude") BigDecimal minLongitude,
                                             @Param("maxLongitude") BigDecimal maxLongitude);
}

