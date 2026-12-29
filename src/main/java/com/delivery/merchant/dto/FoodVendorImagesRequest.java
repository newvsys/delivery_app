package com.delivery.merchant.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;

import java.util.UUID;

/** Replace the food vendor's logo and / or cover image (upload first via POST /v1/uploads). */
public record FoodVendorImagesRequest(
        @Schema(description = "fileId of an uploaded BUSINESS_LOGO")
        UUID logoFileId,

        @Schema(description = "fileId of an uploaded BUSINESS_IMAGE")
        UUID coverImageFileId) {

    @Schema(hidden = true)
    @com.fasterxml.jackson.annotation.JsonIgnore
    @AssertTrue(message = "logoFileId or coverImageFileId is required")
    public boolean isAnyImageGiven() {
        return logoFileId != null || coverImageFileId != null;
    }
}

