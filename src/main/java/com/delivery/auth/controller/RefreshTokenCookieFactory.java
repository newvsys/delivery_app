package com.delivery.auth.controller;

import com.delivery.config.AppSecurityProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Builds the HttpOnly refresh-token cookie used by WEB clients
 * (not readable by JavaScript, so XSS cannot steal it).
 */
@Component
@RequiredArgsConstructor
public class RefreshTokenCookieFactory {

    private final AppSecurityProperties properties;

    public String cookieName() {
        return properties.refresh().cookieName();
    }

    public ResponseCookie create(String rawToken, Instant expiresAt) {
        Duration maxAge = Duration.between(Instant.now(), expiresAt);
        return base(rawToken).maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge).build();
    }

    public ResponseCookie clear() {
        return base("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        AppSecurityProperties.Refresh refresh = properties.refresh();
        return ResponseCookie.from(refresh.cookieName(), value)
                .httpOnly(true)
                .secure(refresh.cookieSecure())
                .sameSite(refresh.cookieSameSite())
                .path(refresh.cookiePath());
    }
}

