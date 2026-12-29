package com.delivery.fleet.dto;

import com.delivery.fleet.model.DeliveryPartnerDocument;
import com.delivery.fleet.model.DeliveryPersonDocument;
import com.delivery.fleet.model.DocumentStatus;
import com.delivery.storage.model.StoredFile;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Document of a delivery partner, delivery person, food vendor or fulfilment center. */
public record DocumentResponse(
        UUID id,
        String documentType,
        String documentNumber,
        @Schema(description = "Uploaded file id (null for legacy documents)")
        UUID fileId,
        @Schema(description = "Short-lived signed download URL; request the document again for a fresh URL")
        String fileUrl,
        String contentType,
        LocalDate expiresOn,
        DocumentStatus status,
        String rejectionReason,
        Instant verifiedAt,
        Instant createdAt) {

    /** @param fileUrl resolved (signed) URL of the document file */
    public static DocumentResponse from(DeliveryPartnerDocument d, String fileUrl) {
        return of(d.getId(), d.getDocumentType().name(), d.getDocumentNumber(), d.getFile(), fileUrl,
                d.getExpiresOn(), d.getStatus(), d.getRejectionReason(), d.getVerifiedAt(), d.getCreatedAt());
    }

    /** @param fileUrl resolved (signed) URL of the document file */
    public static DocumentResponse from(DeliveryPersonDocument d, String fileUrl) {
        return of(d.getId(), d.getDocumentType().name(), d.getDocumentNumber(), d.getFile(), fileUrl,
                d.getExpiresOn(), d.getStatus(), d.getRejectionReason(), d.getVerifiedAt(), d.getCreatedAt());
    }

    public static DocumentResponse of(UUID id, String documentType, String documentNumber, StoredFile file,
                                      String fileUrl, LocalDate expiresOn, DocumentStatus status,
                                      String rejectionReason, Instant verifiedAt, Instant createdAt) {
        return new DocumentResponse(id, documentType, documentNumber, file == null ? null : file.getId(), fileUrl,
                file == null ? null : file.getContentType(), expiresOn, status, rejectionReason, verifiedAt, createdAt);
    }
}

