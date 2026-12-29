package com.delivery.support.service;

import com.delivery.config.SupportChatProperties;
import com.delivery.support.model.ConversationStatus;
import com.delivery.support.repository.SupportConversationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Housekeeping of the support desk: closes chatbot / resolved conversations idle for
 * {@code app.support.inactivity-auto-close} and assigns waiting conversations to agents that got a free slot.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SupportMaintenanceJob {

    private static final int BATCH = 200;

    private final SupportConversationRepository conversationRepository;
    private final SupportCore core;
    private final SupportChatProperties properties;

    @Scheduled(cron = "${app.support.auto-close-cron:0 */10 * * * *}")
    public void run() {
        Instant idleBefore = Instant.now().minus(properties.inactivityAutoClose());
        List<UUID> ids = conversationRepository.findIdleIds(
                EnumSet.of(ConversationStatus.BOT, ConversationStatus.RESOLVED), idleBefore, PageRequest.of(0, BATCH));
        int closed = 0;
        for (UUID id : ids) {
            try {
                if (core.closeIdle(id, idleBefore)) {
                    closed++;
                }
            } catch (RuntimeException ex) {
                log.warn("Could not auto-close support conversationId={}: {}", id, ex.getMessage());
            }
        }
        if (closed > 0) {
            log.info("Auto-closed {} idle support conversation(s)", closed);
        }
        try {
            core.drainQueue();
        } catch (RuntimeException ex) {
            log.warn("Support queue assignment failed: {}", ex.getMessage());
        }
    }
}

