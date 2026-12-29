package com.delivery.support.realtime;

import com.delivery.notification.push.PushNotificationService;
import com.delivery.notification.push.PushNotificationService.PushMessage;
import com.delivery.user.model.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.UUID;

/** Sends support chat FCM pushes (Android / iOS / web) off the request thread; failures are only logged. */
@Slf4j
@Component
@RequiredArgsConstructor
public class SupportPushNotifier {

    private final PushNotificationService pushNotificationService;

    @Async
    public void sendToUsers(Collection<UUID> userIds, PushMessage message) {
        try {
            pushNotificationService.sendToUsers(userIds, message);
        } catch (RuntimeException ex) {
            log.warn("Support chat push failed: {}", ex.getMessage());
        }
    }

    @Async
    public void sendToRole(Role role, PushMessage message) {
        try {
            pushNotificationService.sendToRole(role, message);
        } catch (RuntimeException ex) {
            log.warn("Support chat push to role {} failed: {}", role, ex.getMessage());
        }
    }
}



