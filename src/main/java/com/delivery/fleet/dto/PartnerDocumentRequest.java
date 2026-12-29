package com.delivery.fleet.dto;

import com.delivery.fleet.model.PartnerDocumentType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Business document of a delivery partner. Upload the file first (purpose REGISTRATION_DOCUMENT) via
 * {@code POST /v1/uploads/registration} (during registration) or {@code POST /v1/uploads} (signed in) and send
 * the returned {@code fileId}.
 */
public record PartnerDocumentRequest(
        @NotNull
        PartnerDocumentType documentType,

        @Schema(example = "29ABCDE1234F1Z5")
        @Size(max = 50)
        String documentNumber,

        @Schema(description = "fileId of an uploaded REGISTRATION_DOCUMENT")
        @NotNull
        UUID fileId,

        @FutureOrPresent
        LocalDate expiresOn) {
}

