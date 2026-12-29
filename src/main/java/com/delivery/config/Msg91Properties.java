package com.delivery.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * MSG91 OTP widget settings bound from {@code app.msg91.*}.
 * Secrets (auth key / token auth) must come from the environment, never from source control.
 */
@Validated
@ConfigurationProperties(prefix = "app.msg91")
public record Msg91Properties(
        @NotBlank String baseUrl,
        @NotBlank String authKey,
        @NotBlank String tokenAuth,
        @NotBlank String widgetId,
        @NotBlank String retryChannel,
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout) {
}

