package com.delivery.storage.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Reference to a file uploaded via {@code POST /v1/uploads}. */
public record FileReferenceRequest(
        @Schema(description = "fileId returned by the upload endpoint")
        @NotNull
        UUID fileId) {
}

