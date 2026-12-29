package com.delivery.storage.repository;

import com.delivery.storage.model.StoredFile;
import com.delivery.storage.model.StoredFileStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StoredFileRepository extends JpaRepository<StoredFile, UUID> {

    /** Row lock so the same upload cannot be attached twice concurrently. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from StoredFile f where f.id = :id")
    Optional<StoredFile> findByIdForUpdate(@Param("id") UUID id);

    long countByPhoneVerificationId(UUID phoneVerificationId);

    long countByOwnerUserIdAndStatus(UUID ownerUserId, StoredFileStatus status);

    /** Files to remove from Cloudinary: replaced files and uploads never attached within the pending TTL. */
    @Query("select f from StoredFile f where f.status = com.delivery.storage.model.StoredFileStatus.DISCARDED "
            + "or (f.status = com.delivery.storage.model.StoredFileStatus.PENDING and f.createdAt < :pendingBefore) "
            + "order by f.createdAt")
    List<StoredFile> findCleanupCandidates(@Param("pendingBefore") Instant pendingBefore, Pageable pageable);
}

