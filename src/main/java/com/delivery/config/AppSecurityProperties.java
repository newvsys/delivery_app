package com.delivery.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

/**
 * Strongly-typed security settings bound from {@code app.security.*}.
 */
@Validated
@ConfigurationProperties(prefix = "app.security")
public record AppSecurityProperties(
        @Valid @NotNull Jwt jwt,
        @Valid @NotNull Refresh refresh,
        @Valid @NotNull Login login,
        @Valid @NotNull Password password,
        @Valid @NotNull Cors cors) {

    public record Jwt(
            @NotBlank String secret,
            @NotBlank String issuer,
            @NotBlank String audience,
            @NotNull Duration accessTokenTtl) {
    }

    public record Refresh(
            @NotNull Duration ttl,
            @NotBlank String cookieName,
            @NotBlank String cookiePath,
            boolean cookieSecure,
            @NotBlank String cookieSameSite) {
    }

    public record Login(
            @Min(1) int maxFailedAttempts,
            @NotNull Duration lockDuration) {
    }

    public record Password(
            @Min(4) @Max(31) int bcryptStrength) {
    }

    public record Cors(List<String> allowedOrigins) {
        public Cors {
            allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
        }
    }
}

