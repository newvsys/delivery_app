package com.delivery.storage.model;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

/**
 * Supported file types, detected from the file's leading bytes (magic numbers) - the client supplied
 * content type and file name are never trusted.
 */
public enum FileType {
    PDF("application/pdf", "pdf", "raw"),
    JPEG("image/jpeg", "jpg", "image"),
    PNG("image/png", "png", "image"),
    WEBP("image/webp", "webp", "image");

    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG_MAGIC = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final byte[] JPEG_MAGIC = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] RIFF = "RIFF".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] WEBP_TAG = "WEBP".getBytes(StandardCharsets.US_ASCII);

    private final String contentType;
    private final String extension;
    /** Cloudinary resource type: PDFs are stored as raw files, the rest as images. */
    private final String resourceType;

    FileType(String contentType, String extension, String resourceType) {
        this.contentType = contentType;
        this.extension = extension;
        this.resourceType = resourceType;
    }

    public String contentType() {
        return contentType;
    }

    public String extension() {
        return extension;
    }

    public String resourceType() {
        return resourceType;
    }

    public static Optional<FileType> detect(byte[] bytes) {
        if (startsWith(bytes, PDF_MAGIC, 0)) {
            return Optional.of(PDF);
        }
        if (startsWith(bytes, PNG_MAGIC, 0)) {
            return Optional.of(PNG);
        }
        if (startsWith(bytes, JPEG_MAGIC, 0)) {
            return Optional.of(JPEG);
        }
        if (startsWith(bytes, RIFF, 0) && startsWith(bytes, WEBP_TAG, 8)) {
            return Optional.of(WEBP);
        }
        return Optional.empty();
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix, int offset) {
        return bytes.length >= offset + prefix.length
                && Arrays.equals(bytes, offset, offset + prefix.length, prefix, 0, prefix.length);
    }
}

