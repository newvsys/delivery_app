package com.delivery.storage.service;

import java.time.Duration;

/** Binary storage for images and documents (implemented by Cloudinary; mocked in tests). */
public interface MediaStorage {

    /**
     * @param resourceType {@code image} or {@code raw}
     * @param privateFile  true = only reachable through signed URLs ({@link #privateUrl})
     */
    StoredMedia upload(byte[] bytes, String folder, String resourceType, String extension, boolean privateFile);

    /** Short-lived signed download URL of a private file. */
    String privateUrl(String publicId, String format, String resourceType, Duration ttl);

    /** Removes a file; throws {@link StorageException} on failure so the caller can retry later. */
    void delete(String publicId, String resourceType, String deliveryType);

    /** Result of an upload. */
    record StoredMedia(String provider, String publicId, String resourceType, String deliveryType, String format,
                       String secureUrl, long bytes) {
    }

    class StorageException extends RuntimeException {
        public StorageException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

