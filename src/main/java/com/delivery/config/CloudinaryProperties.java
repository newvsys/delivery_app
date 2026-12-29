package com.delivery.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Cloudinary settings bound from {@code app.cloudinary.*}.
 * Secrets (API key / secret) must come from the environment, never from source control.
 *
 * @param folder          root folder for all assets, e.g. {@code delivery} (documents go to {@code delivery/documents})
 * @param privateUrlTtl   lifetime of the signed URLs handed out for private (KYC) documents
 * @param pendingFileTtl  uploads not attached to a registration / profile within this time are deleted
 */
@Validated
@ConfigurationProperties(prefix = "app.cloudinary")
public record CloudinaryProperties(
        @NotBlank String cloudName,
        @NotBlank String apiKey,
        @NotBlank String apiSecret,
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]+(/[A-Za-z0-9_-]+)*$") String folder,
        @NotNull Duration privateUrlTtl,
        @NotNull Duration pendingFileTtl) {

    /** Never leak the API secret into logs. */
    @Override
    public String toString() {
        return "CloudinaryProperties[cloudName=" + cloudName + ", folder=" + folder + ", apiKey=***, apiSecret=***]";
    }
}

