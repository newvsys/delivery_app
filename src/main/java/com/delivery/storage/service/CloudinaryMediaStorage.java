package com.delivery.storage.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Cloudinary implementation of {@link MediaStorage}.
 * <ul>
 *     <li>Public images: delivery type {@code upload}, served from the permanent {@code secure_url}.</li>
 *     <li>Private documents: delivery type {@code authenticated}; only reachable through short-lived signed
 *     download URLs generated per request.</li>
 *     <li>PDFs are stored as {@code raw} files (Cloudinary blocks PDF delivery as images by default).</li>
 *     <li>Public ids are random; client file names never end up in URLs.</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CloudinaryMediaStorage implements MediaStorage {

    static final String PROVIDER = "CLOUDINARY";
    private static final String PUBLIC = "upload";
    private static final String PRIVATE = "authenticated";

    private final Cloudinary cloudinary;

    @Override
    public StoredMedia upload(byte[] bytes, String folder, String resourceType, String extension, boolean privateFile) {
        String deliveryType = privateFile ? PRIVATE : PUBLIC;
        // raw public ids keep their extension so the downloaded file opens with the right application
        String publicId = UUID.randomUUID().toString().replace("-", "") + ("raw".equals(resourceType) ? "." + extension : "");
        try {
            Map<?, ?> result = cloudinary.uploader().upload(bytes, ObjectUtils.asMap(
                    "folder", folder,
                    "public_id", publicId,
                    "resource_type", resourceType,
                    "type", deliveryType,
                    "overwrite", false));
            Object size = result.get("bytes");
            return new StoredMedia(PROVIDER, (String) result.get("public_id"), resourceType, deliveryType,
                    (String) result.get("format"), (String) result.get("secure_url"),
                    size instanceof Number n ? n.longValue() : bytes.length);
        } catch (Exception e) {
            throw new StorageException("Cloudinary upload failed", e);
        }
    }

    @Override
    public String privateUrl(String publicId, String format, String resourceType, Duration ttl) {
        try {
            return cloudinary.privateDownload(publicId, format == null ? "" : format, ObjectUtils.asMap(
                    "resource_type", resourceType,
                    "type", PRIVATE,
                    "expires_at", Instant.now().plus(ttl).getEpochSecond()));
        } catch (Exception e) {
            throw new StorageException("Could not sign Cloudinary download URL", e);
        }
    }

    @Override
    public void delete(String publicId, String resourceType, String deliveryType) {
        try {
            Map<?, ?> result = cloudinary.uploader().destroy(publicId, ObjectUtils.asMap(
                    "resource_type", resourceType,
                    "type", deliveryType,
                    "invalidate", true));
            log.info("Cloudinary delete publicId={} result={}", publicId, result.get("result"));
        } catch (Exception e) {
            throw new StorageException("Cloudinary delete failed", e);
        }
    }
}

