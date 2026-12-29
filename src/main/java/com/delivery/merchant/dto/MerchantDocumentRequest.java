package com.delivery.merchant.dto;

import com.delivery.merchant.model.MerchantDocumentType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Business / licence document of a food vendor or fulfilment center. Upload the file first (purpose
 * REGISTRATION_DOCUMENT) via {@code POST /v1/uploads/registration} (during registration) or
 * {@code POST /v1/uploads} (signed in) and send the returned {@code fileId}.
 */
public record MerchantDocumentRequest(
        @NotNull
        MerchantDocumentType documentType,

        @Schema(example = "12345678901234")
        @Size(max = 50)
        String documentNumber,

        @Schema(description = "fileId of an uploaded REGISTRATION_DOCUMENT")
        @NotNull
        UUID fileId,

        @FutureOrPresent
        LocalDate expiresOn) {
}

