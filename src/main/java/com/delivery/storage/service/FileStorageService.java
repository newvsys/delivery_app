package com.delivery.storage.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.config.CloudinaryProperties;
import com.delivery.storage.dto.StoredFileResponse;
import com.delivery.storage.model.FilePurpose;
import com.delivery.storage.model.FileType;
import com.delivery.storage.model.StoredFile;
import com.delivery.storage.model.StoredFileStatus;
import com.delivery.storage.repository.StoredFileRepository;
import com.delivery.verification.service.PhoneVerificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Upload, ownership and URL handling of images and documents stored in Cloudinary.
 * <ol>
 *     <li>The client uploads a file and receives a {@code fileId} (status PENDING).
 *     During registration (no account yet) the upload is tied to an OTP-verified phone verification;
 *     afterwards it is tied to the signed-in user.</li>
 *     <li>A registration / document / image request references the {@code fileId}; the file is then
 *     <em>claimed</em> (ATTACHED). A file can only be claimed once, by its owner, for its purpose.</li>
 *     <li>Unclaimed uploads and replaced images are deleted by {@link StoredFileCleanupJob}.</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileStorageService {

    /** Uploads allowed per registration (phone verification) and pending uploads per user. */
    static final int MAX_REGISTRATION_UPLOADS = 25;
    static final int MAX_PENDING_USER_UPLOADS = 50;

    private final MediaStorage mediaStorage;
    private final StoredFileRepository repository;
    private final PhoneVerificationService phoneVerificationService;
    private final CloudinaryProperties properties;

    // ---------------------------------------------------------------- upload

    /** Upload made during registration, before the account exists; the phone must already be OTP verified. */
    public StoredFileResponse uploadForRegistration(MultipartFile file, FilePurpose purpose, UUID phoneVerificationId) {
        phoneVerificationService.requireUsableForRegistration(phoneVerificationId);
        if (repository.countByPhoneVerificationId(phoneVerificationId) >= MAX_REGISTRATION_UPLOADS) {
            throw new ApiException(ErrorCode.LIMIT_REACHED,
                    "At most " + MAX_REGISTRATION_UPLOADS + " files can be uploaded for one registration.");
        }
        StoredFile stored = store(file, purpose);
        stored.setPhoneVerificationId(phoneVerificationId);
        stored = repository.save(stored);
        log.info("Registration file uploaded: fileId={} purpose={} verificationId={}", stored.getId(), purpose, phoneVerificationId);
        return view(stored);
    }

    /** Upload by a signed-in user (new documents, replacement images). */
    public StoredFileResponse uploadForUser(MultipartFile file, FilePurpose purpose, UUID userId) {
        if (repository.countByOwnerUserIdAndStatus(userId, StoredFileStatus.PENDING) >= MAX_PENDING_USER_UPLOADS) {
            throw new ApiException(ErrorCode.LIMIT_REACHED,
                    "Too many unused uploads. Use or wait for the cleanup of earlier uploads.");
        }
        StoredFile stored = store(file, purpose);
        stored.setOwnerUserId(userId);
        stored = repository.save(stored);
        log.info("File uploaded: fileId={} purpose={} userId={}", stored.getId(), purpose, userId);
        return view(stored);
    }

    // ---------------------------------------------------------------- claim

    /**
     * Attaches a file uploaded during registration to the newly created account. Runs inside the registration
     * transaction, so a failed registration leaves the file PENDING (re-usable).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public StoredFile claimForRegistration(UUID fileId, FilePurpose purpose, UUID phoneVerificationId, UUID newUserId) {
        StoredFile file = lockPending(fileId, purpose);
        if (!Objects.equals(file.getPhoneVerificationId(), phoneVerificationId)) {
            throw new ApiException(ErrorCode.INVALID_FILE_REFERENCE);
        }
        return attach(file, newUserId);
    }

    /** Attaches a file uploaded by the signed-in user. Runs inside the caller's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public StoredFile claimForUser(UUID fileId, FilePurpose purpose, UUID userId) {
        StoredFile file = lockPending(fileId, purpose);
        if (!Objects.equals(file.getOwnerUserId(), userId)) {
            throw new ApiException(ErrorCode.INVALID_FILE_REFERENCE);
        }
        return attach(file, userId);
    }

    /** Marks a replaced file for deletion from Cloudinary (done by the cleanup job). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void discard(StoredFile file) {
        if (file != null && file.getStatus() == StoredFileStatus.ATTACHED) {
            file.setStatus(StoredFileStatus.DISCARDED);
        }
    }

    // ---------------------------------------------------------------- URLs

    /** Public URL for images; short-lived signed URL for private documents; null when there is no file. */
    public String urlOf(StoredFile file) {
        if (file == null) {
            return null;
        }
        if (!file.isPrivateFile()) {
            return file.getSecureUrl();
        }
        try {
            return mediaStorage.privateUrl(file.getPublicId(), file.getFormat(), file.getResourceType(),
                    properties.privateUrlTtl());
        } catch (MediaStorage.StorageException e) {
            log.warn("Could not sign URL for fileId={}: {}", file.getId(), e.getMessage());
            return null;
        }
    }

    /** URL of a document: the stored file if present, otherwise a legacy external URL. */
    public String documentUrl(StoredFile file, String legacyUrl) {
        return file == null ? legacyUrl : urlOf(file);
    }

    // ---------------------------------------------------------------- helpers

    private StoredFile store(MultipartFile file, FilePurpose purpose) {
        byte[] bytes = readValidated(file, purpose);
        FileType type = FileType.detect(bytes)
                .filter(purpose.allowedTypes()::contains)
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_FILE, "Unsupported file type. Allowed for "
                        + purpose + ": " + purpose.allowedTypes().stream().map(FileType::extension)
                        .collect(Collectors.joining(", ")) + "."));

        MediaStorage.StoredMedia media;
        try {
            media = mediaStorage.upload(bytes, properties.folder() + "/" + purpose.folder(),
                    type.resourceType(), type.extension(), purpose.isPrivate());
        } catch (MediaStorage.StorageException e) {
            log.error("File upload failed: purpose={} size={}", purpose, bytes.length, e);
            throw new ApiException(ErrorCode.STORAGE_UNAVAILABLE);
        }

        StoredFile stored = new StoredFile();
        stored.setPurpose(purpose);
        stored.setStatus(StoredFileStatus.PENDING);
        stored.setProvider(media.provider());
        stored.setPublicId(media.publicId());
        stored.setResourceType(media.resourceType());
        stored.setDeliveryType(media.deliveryType());
        stored.setFormat(media.format() == null ? type.extension() : media.format());
        stored.setSecureUrl(media.secureUrl());
        stored.setContentType(type.contentType());
        stored.setSizeBytes(bytes.length);
        stored.setOriginalFilename(sanitizeFilename(file.getOriginalFilename()));
        return stored;
    }

    private static byte[] readValidated(MultipartFile file, FilePurpose purpose) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(ErrorCode.INVALID_FILE, "The file is empty.");
        }
        if (file.getSize() > purpose.maxBytes()) {
            throw new ApiException(ErrorCode.FILE_TOO_LARGE,
                    "The file must not be larger than " + purpose.maxBytes() / (1024 * 1024) + " MB.");
        }
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new ApiException(ErrorCode.INVALID_FILE, "The file could not be read.");
        }
    }

    private StoredFile lockPending(UUID fileId, FilePurpose purpose) {
        if (fileId == null) {
            throw new ApiException(ErrorCode.INVALID_FILE_REFERENCE);
        }
        StoredFile file = repository.findByIdForUpdate(fileId)
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_FILE_REFERENCE));
        if (file.getStatus() != StoredFileStatus.PENDING || file.getPurpose() != purpose) {
            throw new ApiException(ErrorCode.INVALID_FILE_REFERENCE);
        }
        return file;
    }

    private static StoredFile attach(StoredFile file, UUID userId) {
        file.setOwnerUserId(userId);
        file.setStatus(StoredFileStatus.ATTACHED);
        file.setAttachedAt(Instant.now());
        return file;
    }

    /** Keeps only the last path segment, strips control characters and limits the length. */
    static String sanitizeFilename(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String base = name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1).replaceAll("\\p{Cntrl}", "").trim();
        if (base.isEmpty()) {
            return null;
        }
        return base.length() > 255 ? base.substring(base.length() - 255) : base;
    }

    StoredFileResponse view(StoredFile file) {
        return new StoredFileResponse(file.getId(), file.getPurpose(), file.getContentType(), file.getSizeBytes(),
                file.getOriginalFilename(), urlOf(file), file.getCreatedAt());
    }
}

