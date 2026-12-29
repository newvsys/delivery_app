package com.delivery.storage.dto;

import com.delivery.storage.model.FilePurpose;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

/** An uploaded file. Use {@code fileId} in registration / document / image requests. */
public record StoredFileResponse(
        @Schema(description = "Reference this id in registration, document and image requests")
        UUID fileId,
        FilePurpose purpose,
        String contentType,
        long sizeBytes,
        String originalFilename,
        @Schema(description = "Public URL for images; short-lived signed URL for private documents")
        String url,
        Instant createdAt) {
}

