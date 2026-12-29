package com.delivery.fleet.dto;

import com.delivery.fleet.model.PersonDocumentType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Identity / licence document of a delivery person. Upload the file first (purpose REGISTRATION_DOCUMENT) via
 * {@code POST /v1/uploads/registration} (during registration) or {@code POST /v1/uploads} (signed in) and send
 * the returned {@code fileId}. For AADHAAR only the last 4 digits of the number are stored.
 */
public record PersonDocumentRequest(
        @NotNull
        PersonDocumentType documentType,

        @Schema(example = "KA0120200012345")
        @Size(max = 50)
        String documentNumber,

        @Schema(description = "fileId of an uploaded REGISTRATION_DOCUMENT")
        @NotNull
        UUID fileId,

        @Schema(description = "Expiry date, e.g. of the driving licence")
        @FutureOrPresent
        LocalDate expiresOn) {

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "Aadhaar number must be 12 digits")
    public boolean isAadhaarNumberValid() {
        return documentType != PersonDocumentType.AADHAAR || documentNumber == null
                || documentNumber.replaceAll("\\s", "").matches("^\\d{12}$");
    }

    /** Never leak document numbers into logs. */
    @Override
    public String toString() {
        return "PersonDocumentRequest[documentType=" + documentType + ", documentNumber=***, fileId=" + fileId + "]";
    }
}

