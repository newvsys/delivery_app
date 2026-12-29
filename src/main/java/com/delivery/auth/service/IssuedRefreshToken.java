package com.delivery.auth.service;

import java.time.Instant;

/** Raw (unhashed) refresh token returned to the client exactly once. */
public record IssuedRefreshToken(String value, Instant expiresAt) {
}

