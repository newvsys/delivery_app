package com.delivery.notification.push;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.user.model.User;
import com.delivery.user.repository.UserRepository;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Registration of FCM tokens by the signed-in app / browser (customer, rider, store, restaurant, admin). */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceTokenService {

    public record RegisterDeviceTokenRequest(
            @Schema(description = "FCM registration token from the Firebase SDK")
            @NotBlank @Size(max = 512) String token,
            @Schema(description = "WEB / ANDROID / IOS; default WEB") DeviceToken.Platform platform) {
    }

    public record UnregisterDeviceTokenRequest(@NotBlank @Size(max = 512) String token) {
    }

    public record DeviceTokenResponse(UUID id, DeviceToken.Platform platform, boolean active, Instant createdAt,
                                      Instant updatedAt) {
        static DeviceTokenResponse from(DeviceToken t) {
            return new DeviceTokenResponse(t.getId(), t.getPlatform(), t.isActive(), t.getCreatedAt(), t.getUpdatedAt());
        }
    }

    private final DeviceTokenRepository tokenRepository;
    private final UserRepository userRepository;

    /** Registers (or moves to this user / re-activates) a token; idempotent. */
    @Transactional
    public DeviceTokenResponse register(UUID userId, RegisterDeviceTokenRequest request) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));
        String token = request.token().trim();
        DeviceToken deviceToken = tokenRepository.findByToken(token).orElseGet(DeviceToken::new);
        deviceToken.setToken(token);
        deviceToken.setUser(user); // a shared device now belongs to whoever signed in last
        deviceToken.setPlatform(request.platform() != null ? request.platform() : DeviceToken.Platform.WEB);
        deviceToken.setActive(true);
        deviceToken = tokenRepository.saveAndFlush(deviceToken);
        log.info("FCM token registered: userId={} platform={} tokenId={}", userId, deviceToken.getPlatform(),
                deviceToken.getId());
        return DeviceTokenResponse.from(deviceToken);
    }

    /** Deactivates the token (e.g. on logout); only the owner can do so, unknown tokens are ignored. */
    @Transactional
    public void unregister(UUID userId, String token) {
        tokenRepository.findByToken(token.trim())
                .filter(t -> t.getUser().getId().equals(userId))
                .ifPresent(t -> {
                    t.setActive(false);
                    log.info("FCM token unregistered: userId={} tokenId={}", userId, t.getId());
                });
    }

    @Transactional(readOnly = true)
    public List<DeviceTokenResponse> myTokens(UUID userId) {
        return tokenRepository.findActiveByUserId(userId).stream().map(DeviceTokenResponse::from).toList();
    }
}

