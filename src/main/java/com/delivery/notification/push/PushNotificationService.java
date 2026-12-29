package com.delivery.notification.push;

import com.delivery.config.FirebaseProperties;
import com.delivery.user.model.Role;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.ApnsConfig;
import com.google.firebase.messaging.Aps;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.MulticastMessage;
import com.google.firebase.messaging.Notification;
import com.google.firebase.messaging.SendResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Sends Firebase Cloud Messaging push notifications to the registered devices of users / roles. Best effort:
 * when Firebase is not initialized or a send fails the error is logged and swallowed, so pushes never break an
 * order flow. Tokens FCM reports as unregistered / invalid are deactivated automatically.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PushNotificationService {

    /** FCM multicast limit. */
    private static final int BATCH_SIZE = 500;
    private static final Set<MessagingErrorCode> DEAD_TOKEN_ERRORS = Set.of(MessagingErrorCode.UNREGISTERED,
            MessagingErrorCode.INVALID_ARGUMENT, MessagingErrorCode.SENDER_ID_MISMATCH);

    /** Title, body and string data (e.g. {@code type}, {@code orderId}) of one push. */
    public record PushMessage(String title, String body, Map<String, String> data) {
    }

    private final FirebaseProperties properties;
    private final DeviceTokenRepository tokenRepository;

    public boolean isReady() {
        return properties.enabled() && !FirebaseApp.getApps().isEmpty();
    }

    /** @return number of devices FCM accepted the message for */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int sendToUsers(Collection<UUID> userIds, PushMessage message) {
        List<UUID> ids = userIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty() || !isReady()) {
            return 0;
        }
        return send(tokenRepository.findActiveTokensByUserIds(ids), message);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int sendToRole(Role role, PushMessage message) {
        if (!isReady()) {
            return 0;
        }
        return send(tokenRepository.findActiveTokensByRole(role), message);
    }

    private int send(List<String> tokens, PushMessage message) {
        List<String> unique = new ArrayList<>(new LinkedHashSet<>(tokens));
        if (unique.isEmpty()) {
            return 0;
        }
        int delivered = 0;
        List<String> dead = new ArrayList<>();
        for (int from = 0; from < unique.size(); from += BATCH_SIZE) {
            List<String> batch = unique.subList(from, Math.min(from + BATCH_SIZE, unique.size()));
            try {
                BatchResponse response = FirebaseMessaging.getInstance().sendEachForMulticast(build(batch, message));
                delivered += response.getSuccessCount();
                List<SendResponse> results = response.getResponses();
                for (int i = 0; i < results.size(); i++) {
                    SendResponse r = results.get(i);
                    if (!r.isSuccessful() && r.getException() != null) {
                        MessagingErrorCode code = r.getException().getMessagingErrorCode();
                        if (code != null && DEAD_TOKEN_ERRORS.contains(code)) {
                            dead.add(batch.get(i));
                        } else {
                            log.warn("FCM send failed: code={} message={}", code, r.getException().getMessage());
                        }
                    }
                }
            } catch (FirebaseMessagingException ex) {
                log.warn("FCM multicast failed: code={} message={}", ex.getMessagingErrorCode(), ex.getMessage());
            } catch (RuntimeException ex) {
                log.warn("FCM multicast failed: {}", ex.getMessage());
            }
        }
        if (!dead.isEmpty()) {
            tokenRepository.deactivate(dead);
            log.info("Deactivated {} invalid FCM token(s)", dead.size());
        }
        log.debug("Push '{}' sent to {}/{} device(s)", message.title(), delivered, unique.size());
        return delivered;
    }

    private static MulticastMessage build(List<String> tokens, PushMessage message) {
        Map<String, String> data = message.data() == null ? Map.<String, String>of() : message.data();
        return MulticastMessage.builder()
                .addAllTokens(tokens)
                .setNotification(Notification.builder().setTitle(message.title()).setBody(message.body()).build())
                .putAllData(data)
                .setAndroidConfig(AndroidConfig.builder().setPriority(AndroidConfig.Priority.HIGH).build())
                .setApnsConfig(ApnsConfig.builder().setAps(Aps.builder().setSound("default").build()).build())
                .build();
    }
}


