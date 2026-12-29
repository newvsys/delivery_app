package com.delivery.storage.service;

import com.delivery.config.CloudinaryProperties;
import com.delivery.storage.model.StoredFile;
import com.delivery.storage.model.StoredFileStatus;
import com.delivery.storage.repository.StoredFileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * Removes from Cloudinary the uploads that were never attached within the pending TTL and the images that were
 * replaced. Failed deletions are retried on the next run.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StoredFileCleanupJob {

    private static final int BATCH_SIZE = 100;

    private final StoredFileRepository repository;
    private final MediaStorage mediaStorage;
    private final CloudinaryProperties properties;

    @Scheduled(cron = "${app.cloudinary.cleanup-cron:0 15 * * * *}")
    public void run() {
        Instant pendingBefore = Instant.now().minus(properties.pendingFileTtl());
        List<StoredFile> candidates = repository.findCleanupCandidates(pendingBefore, PageRequest.of(0, BATCH_SIZE));
        int deleted = 0;
        for (StoredFile file : candidates) {
            try {
                mediaStorage.delete(file.getPublicId(), file.getResourceType(), file.getDeliveryType());
                file.setStatus(StoredFileStatus.DELETED);
                repository.save(file);
                deleted++;
            } catch (MediaStorage.StorageException e) {
                log.warn("Could not delete fileId={} from storage, will retry: {}", file.getId(), e.getMessage());
            } catch (RuntimeException e) {
                // e.g. the file was attached concurrently (optimistic lock); it is no longer a candidate
                log.warn("Skipped cleanup of fileId={}: {}", file.getId(), e.getMessage());
            }
        }
        if (!candidates.isEmpty()) {
            log.info("Stored file cleanup: candidates={} deleted={}", candidates.size(), deleted);
        }
    }
}

