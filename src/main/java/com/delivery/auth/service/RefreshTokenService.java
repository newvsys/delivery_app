package com.delivery.auth.service;

import com.delivery.auth.model.RefreshToken;
import com.delivery.auth.model.RevokeReason;
import com.delivery.auth.repository.RefreshTokenRepository;
import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.config.AppSecurityProperties;
import com.delivery.user.model.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Opaque refresh tokens with rotation and reuse detection.
 * <ul>
 *     <li>256-bit random tokens; only their SHA-256 hash is stored.</li>
 *     <li>Every refresh revokes the presented token and issues a new one in the same family.</li>
 *     <li>Presenting an already-revoked token revokes the entire family (stolen-token defence).</li>
 *     <li>Tokens are bound to the client type they were issued to.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int TOKEN_BYTES = 32;
    private static final int MAX_TOKEN_LENGTH = 128;
    private static final Duration PURGE_RETENTION = Duration.ofDays(7);

    private final RefreshTokenRepository repository;
    private final AppSecurityProperties properties;

    /** Starts a new session (token family) for the user. */
    @Transactional(propagation = Propagation.MANDATORY)
    public IssuedRefreshToken createForNewSession(User user, ClientContext client) {
        return create(user, UUID.randomUUID(), client);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public RotationResult rotate(String rawToken, ClientContext client) {
        RefreshToken current = repository.findByTokenHashForUpdate(hashOrReject(rawToken))
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_REFRESH_TOKEN));
        Instant now = Instant.now();
        User user = current.getUser();

        if (current.isRevoked()) {
            int revoked = repository.revokeFamily(current.getFamilyId(), now, RevokeReason.REUSE_DETECTED);
            log.warn("Refresh token reuse detected: userId={} familyId={} previousRevokeReason={} revokedTokens={}",
                    user.getId(), current.getFamilyId(), current.getRevokeReason(), revoked);
            throw new ApiException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        if (current.isExpired(now)) {
            current.revoke(now, RevokeReason.EXPIRED);
            throw new ApiException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        if (current.getClientType() != client.clientType()) {
            log.warn("Refresh token presented by a different client type: userId={} issuedTo={} presentedBy={}",
                    user.getId(), current.getClientType(), client.clientType());
            throw new ApiException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        if (!user.isActive()) {
            repository.revokeFamily(current.getFamilyId(), now, RevokeReason.ACCOUNT_DISABLED);
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        }

        current.revoke(now, RevokeReason.ROTATED);
        IssuedRefreshToken next = create(user, current.getFamilyId(), client);
        return new RotationResult(user, next);
    }

    /** Revokes the session the given token belongs to. Silently ignores unknown tokens (idempotent logout). */
    @Transactional
    public void revokeSession(String rawToken) {
        if (!isPlausible(rawToken)) {
            return;
        }
        repository.findByTokenHash(hash(rawToken))
                .ifPresent(token -> repository.revokeFamily(token.getFamilyId(), Instant.now(), RevokeReason.LOGOUT));
    }

    @Transactional
    public int revokeAllForUser(UUID userId, RevokeReason reason) {
        return repository.revokeAllForUser(userId, Instant.now(), reason);
    }

    /** Daily cleanup of long-expired tokens. */
    @Scheduled(cron = "${app.security.refresh.purge-cron:0 30 3 * * *}")
    @Transactional
    public void purgeExpired() {
        int deleted = repository.deleteExpiredBefore(Instant.now().minus(PURGE_RETENTION));
        if (deleted > 0) {
            log.info("Purged {} expired refresh tokens", deleted);
        }
    }

    private IssuedRefreshToken create(User user, UUID familyId, ClientContext client) {
        String raw = generateRawToken();
        RefreshToken token = new RefreshToken();
        token.setUser(user);
        token.setTokenHash(hash(raw));
        token.setFamilyId(familyId);
        token.setClientType(client.clientType());
        token.setDeviceName(client.deviceName());
        token.setIpAddress(client.ipAddress());
        token.setExpiresAt(Instant.now().plus(properties.refresh().ttl()));
        repository.save(token);
        return new IssuedRefreshToken(raw, token.getExpiresAt());
    }

    private static String hashOrReject(String rawToken) {
        if (!isPlausible(rawToken)) {
            throw new ApiException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        return hash(rawToken);
    }

    private static boolean isPlausible(String rawToken) {
        return rawToken != null && !rawToken.isBlank() && rawToken.length() <= MAX_TOKEN_LENGTH;
    }

    private static String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    public record RotationResult(User user, IssuedRefreshToken refreshToken) {
    }
}

