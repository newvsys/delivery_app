package com.delivery.support.realtime;

import com.delivery.notification.push.PushNotificationService.PushMessage;
import com.delivery.support.dto.SupportRealtimeEvent;
import com.delivery.user.model.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Delivers support chat events to connected clients over STOMP and, for users without an open WebSocket
 * (app in background / closed), as FCM push notifications. Everything is sent only after the surrounding
 * transaction commits, in the order it was requested.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SupportNotifier {

    /** Per-user queue every chat participant subscribes to: {@code /user/queue/support}. */
    public static final String USER_QUEUE = "/queue/support";
    /** Feed of conversation changes for the agent desk (agents / admins only). */
    public static final String DESK_TOPIC = "/topic/support.desk";
    /** Errors of STOMP SEND frames: {@code /user/queue/errors}. */
    public static final String ERROR_QUEUE = "/queue/errors";

    public static final String PUSH_TYPE = "SUPPORT_CHAT";

    private final SimpMessagingTemplate messagingTemplate;
    private final SimpUserRegistry userRegistry;
    private final SupportPushNotifier pushNotifier;

    public void toUser(UUID userId, String type, UUID conversationId, Object data) {
        if (userId == null) {
            return;
        }
        SupportRealtimeEvent event = new SupportRealtimeEvent(type, conversationId, Instant.now(), data);
        afterCommit(() -> messagingTemplate.convertAndSendToUser(userId.toString(), USER_QUEUE, event));
    }

    /** Immediate (non-transactional) delivery, e.g. typing indicators. */
    public void toUserNow(UUID userId, String type, UUID conversationId, Object data) {
        if (userId != null) {
            safely(() -> messagingTemplate.convertAndSendToUser(userId.toString(), USER_QUEUE,
                    new SupportRealtimeEvent(type, conversationId, Instant.now(), data)));
        }
    }

    public void toDesk(String type, UUID conversationId, Object data) {
        SupportRealtimeEvent event = new SupportRealtimeEvent(type, conversationId, Instant.now(), data);
        afterCommit(() -> messagingTemplate.convertAndSend(DESK_TOPIC, event));
    }

    /** FCM push to the user only if they have no live STOMP session at commit time. */
    public void pushIfOffline(UUID userId, UUID conversationId, String title, String body) {
        if (userId == null) {
            return;
        }
        afterCommit(() -> {
            if (userRegistry.getUser(userId.toString()) == null) {
                pushNotifier.sendToUsers(List.of(userId), message(conversationId, title, body));
            }
        });
    }

    public void pushToRole(Role role, UUID conversationId, String title, String body) {
        afterCommit(() -> pushNotifier.sendToRole(role, message(conversationId, title, body)));
    }

    public boolean isOnline(UUID userId) {
        return userId != null && userRegistry.getUser(userId.toString()) != null;
    }

    private static PushMessage message(UUID conversationId, String title, String body) {
        return new PushMessage(title, body, Map.of("type", PUSH_TYPE, "conversationId", conversationId.toString()));
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    safely(action);
                }
            });
        } else {
            safely(action);
        }
    }

    private static void safely(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            log.warn("Support chat realtime delivery failed: {}", ex.getMessage());
        }
    }
}

