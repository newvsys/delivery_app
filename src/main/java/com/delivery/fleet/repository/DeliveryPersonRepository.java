package com.delivery.fleet.repository;

import com.delivery.fleet.model.DeliveryPerson;
import com.delivery.fleet.model.EngagementType;
import com.delivery.fleet.model.VerificationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface DeliveryPersonRepository extends JpaRepository<DeliveryPerson, UUID> {

    /** Row lock; serializes partner join / approval for one rider (at most one ACTIVE partner). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from DeliveryPerson p where p.id = :id")
    Optional<DeliveryPerson> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = "user")
    Optional<DeliveryPerson> findByUserId(UUID userId);

    /** Id only (lets callers lock other rows first and then lock / load the rider fresh). */
    @Query("select p.id from DeliveryPerson p where p.user.id = :userId")
    Optional<UUID> findIdByUserId(@Param("userId") UUID userId);

    /** Frequent GPS pings: a bulk update that does not bump the version (no conflicts with dispatch changes). */
    @Modifying
    @Query("""
            update DeliveryPerson p set p.currentLatitude = :latitude, p.currentLongitude = :longitude,
                   p.lastLocationAt = :at
            where p.id = :id
            """)
    int updateLocation(@Param("id") UUID id, @Param("latitude") BigDecimal latitude,
                       @Param("longitude") BigDecimal longitude, @Param("at") Instant at);

    @EntityGraph(attributePaths = "user")
    Optional<DeliveryPerson> findWithUserById(UUID id);

    @EntityGraph(attributePaths = "user")
    Page<DeliveryPerson> findByVerificationStatus(VerificationStatus status, Pageable pageable);

    long countByVerificationStatus(VerificationStatus status);

    @EntityGraph(attributePaths = "user")
    Page<DeliveryPerson> findAllBy(Pageable pageable);

    @EntityGraph(attributePaths = "user")
    Page<DeliveryPerson> findByEngagementType(EngagementType engagementType, Pageable pageable);

    @EntityGraph(attributePaths = "user")
    Page<DeliveryPerson> findByVerificationStatusAndEngagementType(VerificationStatus status,
                                                                   EngagementType engagementType, Pageable pageable);

    /**
     * {@code [userId, latitude, longitude]} of approved ONLINE (free) riders inside the bounding box, e.g. to push a
     * new delivery request to riders near a store.
     */
    @Query("""
            select p.user.id, p.currentLatitude, p.currentLongitude from DeliveryPerson p
            where p.availabilityStatus = com.delivery.fleet.model.AvailabilityStatus.ONLINE
              and p.verificationStatus = com.delivery.fleet.model.VerificationStatus.ACTIVE
              and p.currentLatitude between :minLatitude and :maxLatitude
              and p.currentLongitude between :minLongitude and :maxLongitude
            """)
    java.util.List<Object[]> findOnlineRidersIn(@Param("minLatitude") BigDecimal minLatitude,
                                                @Param("maxLatitude") BigDecimal maxLatitude,
                                                @Param("minLongitude") BigDecimal minLongitude,
                                                @Param("maxLongitude") BigDecimal maxLongitude,
                                                Pageable pageable);
}
